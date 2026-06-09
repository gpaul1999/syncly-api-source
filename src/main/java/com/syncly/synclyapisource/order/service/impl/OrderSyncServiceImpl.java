package com.syncly.synclyapisource.order.service.impl;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.inventory.service.InventoryEventHandler;
import com.syncly.synclyapisource.notification.service.NotificationEventHandler;
import com.syncly.synclyapisource.order.entity.Order;
import com.syncly.synclyapisource.order.entity.OrderItem;
import com.syncly.synclyapisource.order.entity.OrderStatusHistory;
import com.syncly.synclyapisource.order.repository.OrderItemRepository;
import com.syncly.synclyapisource.order.repository.OrderRepository;
import com.syncly.synclyapisource.order.repository.OrderStatusHistoryRepository;
import com.syncly.synclyapisource.order.service.OrderSyncService;
import com.syncly.synclyapisource.platform.Platform;
import com.syncly.synclyapisource.platform.PlatformAdapter;
import com.syncly.synclyapisource.platform.dto.OrderSyncFilter;
import com.syncly.synclyapisource.platform.dto.PlatformOrder;
import com.syncly.synclyapisource.platform.dto.PlatformOrderItem;
import com.syncly.synclyapisource.platform.dto.ShopCredentials;
import com.syncly.synclyapisource.shop.repository.ShopRepository;
import com.syncly.synclyapisource.shop.service.TokenEncryptionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
public class OrderSyncServiceImpl implements OrderSyncService {

    private final ShopRepository shopRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final OrderStatusHistoryRepository historyRepository;
    private final TokenEncryptionService encryptionService;
    private final Map<Platform, PlatformAdapter> adapters;
    private final InventoryEventHandler inventoryEventHandler;
    private final NotificationEventHandler notificationEventHandler;

    public OrderSyncServiceImpl(
            ShopRepository shopRepository,
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            OrderStatusHistoryRepository historyRepository,
            TokenEncryptionService encryptionService,
            List<PlatformAdapter> adapterList,
            InventoryEventHandler inventoryEventHandler,
            NotificationEventHandler notificationEventHandler) {
        this.shopRepository = shopRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.historyRepository = historyRepository;
        this.encryptionService = encryptionService;
        this.adapters = adapterList.stream()
                .collect(Collectors.toMap(PlatformAdapter::getPlatform, Function.identity()));
        this.inventoryEventHandler = inventoryEventHandler;
        this.notificationEventHandler = notificationEventHandler;
    }

    @Override
    public Mono<Order> syncOrder(UUID shopId, String platformOrderId) {
        return loadCredentials(shopId)
                .flatMap(pair -> {
                    PlatformAdapter adapter = adapters.get(pair.platform());
                    return adapter.getOrderDetail(pair.credentials(), platformOrderId);
                })
                .flatMap(platformOrder -> upsertOrder(shopId, platformOrder));
    }

    @Override
    public Mono<Void> syncOrdersInRange(UUID shopId, OffsetDateTime from, OffsetDateTime to) {
        return loadCredentials(shopId)
                .flatMapMany(pair -> {
                    PlatformAdapter adapter = adapters.get(pair.platform());
                    OrderSyncFilter filter = OrderSyncFilter.builder()
                            .from(from)
                            .to(to)
                            .build();
                    return adapter.getOrders(pair.credentials(), filter);
                })
                .flatMap(platformOrder -> upsertOrder(shopId, platformOrder)
                        .onErrorResume(e -> {
                            log.error("Failed to upsert order {} for shop {}: {}",
                                    platformOrder.getPlatformOrderId(), shopId, e.getMessage());
                            return Mono.empty();
                        }))
                .then();
    }

    // ── Upsert logic ──────────────────────────────────────────────────────────

    private Mono<Order> upsertOrder(UUID shopId, PlatformOrder platformOrder) {
        return orderRepository.findByShopIdAndPlatformOrderId(shopId, platformOrder.getPlatformOrderId())
                .flatMap(existing -> updateExistingOrder(existing, platformOrder))
                .switchIfEmpty(Mono.defer(() -> createNewOrder(shopId, platformOrder)));
    }

    private Mono<Order> updateExistingOrder(Order existing, PlatformOrder platformOrder) {
        String previousStatus = existing.getStatus();
        String newStatus = platformOrder.getSynclyStatus().name();
        boolean statusChanged = !newStatus.equals(previousStatus);

        existing.setStatus(newStatus);
        existing.setBuyerName(platformOrder.getBuyerName());
        existing.setBuyerPhone(platformOrder.getBuyerPhone());
        existing.setShippingAddress(platformOrder.getShippingAddress());
        existing.setPaymentMethod(platformOrder.getPaymentMethod());
        existing.setNote(platformOrder.getNote());
        existing.setUpdatedAt(OffsetDateTime.now());

        return orderRepository.save(existing)
                .flatMap(saved -> {
                    if (!statusChanged) return Mono.just(saved);
                    return addStatusHistory(saved.getId(), previousStatus, newStatus)
                            .then(inventoryEventHandler
                                    .onStatusChanged(saved, previousStatus, newStatus)
                                    .onErrorResume(e -> {
                                        log.warn("Inventory update failed for order {}: {}",
                                                saved.getId(), e.getMessage());
                                        return Mono.empty();
                                    }))
                            .then(notificationEventHandler
                                    .onStatusChanged(saved, newStatus)
                                    .onErrorResume(e -> {
                                        log.warn("Status notification failed for order {}: {}",
                                                saved.getId(), e.getMessage());
                                        return Mono.empty();
                                    }))
                            .thenReturn(saved);
                });
    }

    private Mono<Order> createNewOrder(UUID shopId, PlatformOrder platformOrder) {
        Order order = Order.builder()
                .id(UUID.randomUUID())
                .shopId(shopId)
                .platformOrderId(platformOrder.getPlatformOrderId())
                .status(platformOrder.getSynclyStatus().name())
                .totalAmount(platformOrder.getTotalAmount() != null
                        ? platformOrder.getTotalAmount() : BigDecimal.ZERO)
                .currency(platformOrder.getCurrency() != null ? platformOrder.getCurrency() : "VND")
                .buyerName(platformOrder.getBuyerName())
                .buyerPhone(platformOrder.getBuyerPhone())
                .shippingAddress(platformOrder.getShippingAddress())
                .paymentMethod(platformOrder.getPaymentMethod())
                .note(platformOrder.getNote())
                .platformCreatedAt(platformOrder.getPlatformCreatedAt())
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();

        return orderRepository.save(order)
                .flatMap(saved ->
                        saveOrderItems(saved.getId(), platformOrder.getItems())
                                .then(addStatusHistory(saved.getId(), null, saved.getStatus()))
                                .then(notificationEventHandler
                                        .onNewOrder(saved)
                                        .onErrorResume(e -> {
                                            log.warn("New order notification failed for order {}: {}",
                                                    saved.getId(), e.getMessage());
                                            return Mono.empty();
                                        }))
                                .thenReturn(saved));
    }

    private Mono<Void> saveOrderItems(UUID orderId, List<PlatformOrderItem> items) {
        if (items == null || items.isEmpty()) return Mono.empty();

        List<OrderItem> entities = items.stream()
                .map(i -> OrderItem.builder()
                        .id(UUID.randomUUID())
                        .orderId(orderId)
                        .platformSku(i.getPlatformSku())
                        .productName(i.getProductName())
                        .quantity(i.getQuantity())
                        .unitPrice(i.getUnitPrice() != null ? i.getUnitPrice() : BigDecimal.ZERO)
                        .totalPrice(i.getTotalPrice() != null ? i.getTotalPrice() : BigDecimal.ZERO)
                        .build())
                .collect(Collectors.toList());

        return orderItemRepository.saveAll(entities).then();
    }

    private Mono<Void> addStatusHistory(UUID orderId, String from, String to) {
        OrderStatusHistory entry = OrderStatusHistory.builder()
                .id(UUID.randomUUID())
                .orderId(orderId)
                .fromStatus(from)
                .toStatus(to)
                .createdAt(OffsetDateTime.now())
                .build();
        return historyRepository.save(entry).then();
    }

    // ── Credential loading ────────────────────────────────────────────────────

    private Mono<ShopPlatformPair> loadCredentials(UUID shopId) {
        return shopRepository.findById(shopId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.SHOP_NOT_FOUND,
                        "Shop not found: " + shopId)))
                .map(shop -> {
                    String decryptedToken = encryptionService.decrypt(shop.getAccessToken());
                    ShopCredentials credentials = ShopCredentials.builder()
                            .accessToken(decryptedToken)
                            .platformShopId(shop.getPlatformShopId())
                            .shopCipher(shop.getShopCipher())
                            .build();
                    Platform platform = Platform.valueOf(shop.getPlatform());
                    return new ShopPlatformPair(platform, credentials);
                });
    }

    private record ShopPlatformPair(Platform platform, ShopCredentials credentials) {}
}
