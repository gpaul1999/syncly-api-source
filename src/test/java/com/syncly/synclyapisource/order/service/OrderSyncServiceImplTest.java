package com.syncly.synclyapisource.order.service;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.inventory.service.InventoryEventHandler;
import com.syncly.synclyapisource.notification.service.NotificationEventHandler;
import com.syncly.synclyapisource.order.entity.Order;
import com.syncly.synclyapisource.order.entity.OrderItem;
import com.syncly.synclyapisource.order.entity.OrderStatusHistory;
import com.syncly.synclyapisource.order.enums.OrderStatus;
import com.syncly.synclyapisource.order.repository.OrderItemRepository;
import com.syncly.synclyapisource.order.repository.OrderRepository;
import com.syncly.synclyapisource.order.repository.OrderStatusHistoryRepository;
import com.syncly.synclyapisource.order.service.impl.OrderSyncServiceImpl;
import com.syncly.synclyapisource.platform.Platform;
import com.syncly.synclyapisource.platform.PlatformAdapter;
import com.syncly.synclyapisource.platform.dto.PlatformOrder;
import com.syncly.synclyapisource.platform.dto.PlatformOrderItem;
import com.syncly.synclyapisource.shop.entity.Shop;
import com.syncly.synclyapisource.shop.repository.ShopRepository;
import com.syncly.synclyapisource.shop.service.TokenEncryptionService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class OrderSyncServiceImplTest {

    @Mock private ShopRepository                  shopRepository;
    @Mock private OrderRepository                 orderRepository;
    @Mock private OrderItemRepository             orderItemRepository;
    @Mock private OrderStatusHistoryRepository    historyRepository;
    @Mock private TokenEncryptionService          encryptionService;
    @Mock private PlatformAdapter                 shopeeAdapter;
    @Mock private InventoryEventHandler           inventoryEventHandler;
    @Mock private NotificationEventHandler        notificationEventHandler;

    private OrderSyncServiceImpl service;

    private final UUID shopId  = UUID.randomUUID();
    private final UUID orderId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(shopeeAdapter.getPlatform()).thenReturn(Platform.SHOPEE);
        service = new OrderSyncServiceImpl(
                shopRepository, orderRepository, orderItemRepository,
                historyRepository, encryptionService,
                List.of(shopeeAdapter),
                inventoryEventHandler, notificationEventHandler);
    }

    // ── syncOrder — new order ─────────────────────────────────────────────────

    @Test
    void syncOrder_newOrder_createsOrderAndItems() {
        Shop shop = shopeeShop(shopId);
        PlatformOrder platformOrder = buildPlatformOrder("ORDER-001", "PENDING");

        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop));
        when(encryptionService.decrypt("enc-access")).thenReturn("plain-access");
        when(shopeeAdapter.getOrderDetail(any(), eq("ORDER-001"))).thenReturn(Mono.just(platformOrder));
        when(orderRepository.findByShopIdAndPlatformOrderId(shopId, "ORDER-001"))
                .thenReturn(Mono.empty());
        when(orderRepository.save(any(Order.class)))
                .thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(orderItemRepository.saveAll(anyList()))
                .thenReturn(Flux.fromIterable(List.of(new OrderItem())));
        when(historyRepository.save(any(OrderStatusHistory.class)))
                .thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(notificationEventHandler.onNewOrder(any())).thenReturn(Mono.empty());

        StepVerifier.create(service.syncOrder(shopId, "ORDER-001"))
                .assertNext(o -> {
                    assertThat(o.getPlatformOrderId()).isEqualTo("ORDER-001");
                    assertThat(o.getShopId()).isEqualTo(shopId);
                })
                .verifyComplete();

        verify(orderItemRepository).saveAll(anyList());
        verify(notificationEventHandler).onNewOrder(any());
    }

    // ── syncOrder — existing order, no status change ──────────────────────────

    @Test
    void syncOrder_existingOrder_noStatusChange_updatesFieldsOnly() {
        Shop shop = shopeeShop(shopId);
        PlatformOrder platformOrder = buildPlatformOrder("ORDER-002", "PENDING");
        Order existing = existingOrder(shopId, "ORDER-002", "PENDING");

        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop));
        when(encryptionService.decrypt("enc-access")).thenReturn("plain-access");
        when(shopeeAdapter.getOrderDetail(any(), eq("ORDER-002"))).thenReturn(Mono.just(platformOrder));
        when(orderRepository.findByShopIdAndPlatformOrderId(shopId, "ORDER-002"))
                .thenReturn(Mono.just(existing));
        when(orderRepository.save(any(Order.class)))
                .thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(service.syncOrder(shopId, "ORDER-002"))
                .assertNext(o -> assertThat(o.getStatus()).isEqualTo("PENDING"))
                .verifyComplete();

        verifyNoInteractions(historyRepository);
        verifyNoInteractions(inventoryEventHandler);
        verifyNoInteractions(notificationEventHandler);
    }

    // ── syncOrder — existing order, status change ─────────────────────────────

    @Test
    void syncOrder_existingOrder_statusChanged_firesEventsAndHistory() {
        Shop shop = shopeeShop(shopId);
        PlatformOrder platformOrder = buildPlatformOrder("ORDER-003", "CONFIRMED");
        Order existing = existingOrder(shopId, "ORDER-003", "PENDING");

        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop));
        when(encryptionService.decrypt("enc-access")).thenReturn("plain-access");
        when(shopeeAdapter.getOrderDetail(any(), eq("ORDER-003"))).thenReturn(Mono.just(platformOrder));
        when(orderRepository.findByShopIdAndPlatformOrderId(shopId, "ORDER-003"))
                .thenReturn(Mono.just(existing));
        when(orderRepository.save(any(Order.class)))
                .thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(historyRepository.save(any(OrderStatusHistory.class)))
                .thenAnswer(inv -> Mono.just(inv.getArgument(0)));
        when(inventoryEventHandler.onStatusChanged(any(), eq("PENDING"), eq("CONFIRMED")))
                .thenReturn(Mono.empty());
        when(notificationEventHandler.onStatusChanged(any(), eq("CONFIRMED")))
                .thenReturn(Mono.empty());

        StepVerifier.create(service.syncOrder(shopId, "ORDER-003"))
                .assertNext(o -> assertThat(o.getStatus()).isEqualTo("CONFIRMED"))
                .verifyComplete();

        verify(historyRepository).save(argThat(h ->
                "PENDING".equals(h.getFromStatus()) && "CONFIRMED".equals(h.getToStatus())));
        verify(inventoryEventHandler).onStatusChanged(any(), eq("PENDING"), eq("CONFIRMED"));
        verify(notificationEventHandler).onStatusChanged(any(), eq("CONFIRMED"));
    }

    // ── syncOrder — shop not found ────────────────────────────────────────────

    @Test
    void syncOrder_shopNotFound_throwsShopNotFound() {
        when(shopRepository.findById(shopId)).thenReturn(Mono.empty());

        StepVerifier.create(service.syncOrder(shopId, "ORDER-X"))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.SHOP_NOT_FOUND)
                .verify();
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private Shop shopeeShop(UUID id) {
        return Shop.builder()
                .id(id)
                .userId(UUID.randomUUID())
                .platform("SHOPEE")
                .platformShopId("shop-001")
                .accessToken("enc-access")
                .refreshToken("enc-refresh")
                .status("ACTIVE")
                .build();
    }

    private PlatformOrder buildPlatformOrder(String platformOrderId, String statusName) {
        return PlatformOrder.builder()
                .platformOrderId(platformOrderId)
                .platformStatus(statusName)
                .synclyStatus(OrderStatus.valueOf(statusName))
                .totalAmount(BigDecimal.valueOf(150000))
                .currency("VND")
                .buyerName("Nguyen Van A")
                .items(List.of(
                        PlatformOrderItem.builder()
                                .platformSku("SKU-001")
                                .productName("Product A")
                                .quantity(2)
                                .unitPrice(BigDecimal.valueOf(75000))
                                .totalPrice(BigDecimal.valueOf(150000))
                                .build()
                ))
                .platformCreatedAt(OffsetDateTime.now())
                .build();
    }

    private Order existingOrder(UUID shopId, String platformOrderId, String status) {
        return Order.builder()
                .id(orderId)
                .shopId(shopId)
                .platformOrderId(platformOrderId)
                .status(status)
                .totalAmount(BigDecimal.valueOf(150000))
                .currency("VND")
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();
    }
}
