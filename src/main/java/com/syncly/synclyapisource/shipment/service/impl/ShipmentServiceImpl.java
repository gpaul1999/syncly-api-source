package com.syncly.synclyapisource.shipment.service.impl;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.order.entity.Order;
import com.syncly.synclyapisource.order.entity.OrderItem;
import com.syncly.synclyapisource.order.repository.OrderItemRepository;
import com.syncly.synclyapisource.order.repository.OrderRepository;
import com.syncly.synclyapisource.shipment.dto.*;
import com.syncly.synclyapisource.shipment.entity.Shipment;
import com.syncly.synclyapisource.shipment.entity.ShipmentStatusHistory;
import com.syncly.synclyapisource.shipment.enums.ShipmentCarrier;
import com.syncly.synclyapisource.shipment.enums.ShipmentStatus;
import com.syncly.synclyapisource.shipment.provider.ShipmentProvider;
import com.syncly.synclyapisource.shipment.repository.ShipmentRepository;
import com.syncly.synclyapisource.shipment.repository.ShipmentStatusHistoryRepository;
import com.syncly.synclyapisource.shipment.service.ShipmentService;
import com.syncly.synclyapisource.shop.repository.ShopRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
public class ShipmentServiceImpl implements ShipmentService {

    private static final Set<String> CANCELLABLE_STATUSES =
            Set.of(ShipmentStatus.CREATED.name(), ShipmentStatus.PICKED_UP.name());

    private final ShipmentRepository shipmentRepository;
    private final ShipmentStatusHistoryRepository historyRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;
    private final ShopRepository shopRepository;
    private final Map<ShipmentCarrier, ShipmentProvider> providers;

    public ShipmentServiceImpl(
            ShipmentRepository shipmentRepository,
            ShipmentStatusHistoryRepository historyRepository,
            OrderRepository orderRepository,
            OrderItemRepository orderItemRepository,
            ShopRepository shopRepository,
            List<ShipmentProvider> providerList) {
        this.shipmentRepository = shipmentRepository;
        this.historyRepository = historyRepository;
        this.orderRepository = orderRepository;
        this.orderItemRepository = orderItemRepository;
        this.shopRepository = shopRepository;
        this.providers = providerList.stream()
                .collect(Collectors.toMap(ShipmentProvider::getCarrier, Function.identity()));
    }

    @Override
    public Mono<ShipmentResponse> createShipment(UUID userId, CreateShipmentRequest request) {
        ShipmentProvider provider = resolveProvider(request.getCarrier());

        return orderRepository.findById(request.getOrderId())
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.ORDER_NOT_FOUND,
                        "Order not found: " + request.getOrderId())))
                .flatMap(order -> verifyOrderOwnership(order, userId)
                        .thenReturn(order))
                .flatMap(order ->
                        shipmentRepository.findByOrderIdAndDeletedAtIsNull(order.getId())
                                .flatMap(existing -> Mono.<Order>error(new AppException(
                                        ErrorCode.SHIPMENT_ALREADY_EXISTS,
                                        "Order " + order.getId() + " already has a shipment")))
                                .switchIfEmpty(Mono.just(order)))
                .flatMap(order ->
                        orderItemRepository.findByOrderId(order.getId())
                                .collectList()
                                .flatMap(items -> {
                                    ShipmentOrder shipmentOrder = buildShipmentOrder(order, items, request);
                                    return provider.createShipment(shipmentOrder)
                                            .flatMap(result -> saveNewShipment(order, request, result));
                                }))
                .map(ShipmentResponse::from);
    }

    @Override
    public Mono<ShipmentResponse> getShipment(UUID shipmentId, UUID userId) {
        return loadAndVerify(shipmentId, userId)
                .map(ShipmentResponse::from);
    }

    @Override
    public Mono<ShipmentResponse> getShipmentByOrder(UUID orderId, UUID userId) {
        return orderRepository.findById(orderId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.ORDER_NOT_FOUND,
                        "Order not found: " + orderId)))
                .flatMap(order -> verifyOrderOwnership(order, userId).thenReturn(order))
                .flatMap(order -> shipmentRepository.findByOrderIdAndDeletedAtIsNull(order.getId()))
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.SHIPMENT_NOT_FOUND,
                        "No shipment for order: " + orderId)))
                .map(ShipmentResponse::from);
    }

    @Override
    public Flux<ShipmentResponse> listShipments(UUID userId) {
        return shopRepository.findByUserIdAndDeletedAtIsNull(userId)
                .map(shop -> shop.getId())
                .collectList()
                .flatMapMany(shopIds -> {
                    if (shopIds.isEmpty()) return Flux.empty();
                    return shipmentRepository.findByShopIdInAndDeletedAtIsNull(
                            shopIds.toArray(new UUID[0]));
                })
                .map(ShipmentResponse::from);
    }

    @Override
    public Mono<ShipmentResponse> syncTracking(UUID shipmentId, UUID userId) {
        return loadAndVerify(shipmentId, userId)
                .flatMap(shipment -> {
                    ShipmentProvider provider = resolveProvider(
                            ShipmentCarrier.valueOf(shipment.getCarrier()));
                    return provider.getTracking(shipment.getTrackingCode())
                            .flatMap(tracking -> {
                                String mappedStatus = mapCarrierStatus(
                                        ShipmentCarrier.valueOf(shipment.getCarrier()),
                                        tracking.getCurrentStatus());
                                if (mappedStatus.equals(shipment.getStatus())) {
                                    return Mono.just(shipment);
                                }
                                String prevStatus = shipment.getStatus();
                                shipment.setStatus(mappedStatus);
                                shipment.setUpdatedAt(OffsetDateTime.now());
                                return shipmentRepository.save(shipment)
                                        .flatMap(saved -> appendHistory(
                                                saved.getId(), prevStatus, mappedStatus,
                                                tracking.getCurrentStatus())
                                                .thenReturn(saved));
                            });
                })
                .map(ShipmentResponse::from);
    }

    @Override
    public Mono<ShipmentResponse> cancelShipment(UUID shipmentId, UUID userId) {
        return loadAndVerify(shipmentId, userId)
                .flatMap(shipment -> {
                    if (!CANCELLABLE_STATUSES.contains(shipment.getStatus())) {
                        return Mono.error(new AppException(ErrorCode.SHIPMENT_CANNOT_CANCEL,
                                "Cannot cancel shipment in status: " + shipment.getStatus()));
                    }
                    ShipmentProvider provider = resolveProvider(
                            ShipmentCarrier.valueOf(shipment.getCarrier()));
                    return provider.cancelShipment(shipment.getTrackingCode())
                            .then(Mono.defer(() -> {
                                String prev = shipment.getStatus();
                                shipment.setStatus(ShipmentStatus.CANCELLED.name());
                                shipment.setUpdatedAt(OffsetDateTime.now());
                                return shipmentRepository.save(shipment)
                                        .flatMap(saved -> appendHistory(
                                                saved.getId(), prev,
                                                ShipmentStatus.CANCELLED.name(), "Cancelled by seller")
                                                .thenReturn(saved));
                            }));
                })
                .map(ShipmentResponse::from);
    }

    @Override
    public Mono<String> getLabelUrl(UUID shipmentId, UUID userId) {
        return loadAndVerify(shipmentId, userId)
                .flatMap(shipment -> {
                    // Return cached label URL if available
                    if (shipment.getLabelUrl() != null && !shipment.getLabelUrl().isBlank()) {
                        return Mono.just(shipment.getLabelUrl());
                    }
                    ShipmentProvider provider = resolveProvider(
                            ShipmentCarrier.valueOf(shipment.getCarrier()));
                    return provider.getLabelUrl(shipment.getTrackingCode())
                            .flatMap(url -> {
                                shipment.setLabelUrl(url);
                                shipment.setUpdatedAt(OffsetDateTime.now());
                                return shipmentRepository.save(shipment).thenReturn(url);
                            });
                });
    }

    @Override
    public Mono<Void> applyCarrierStatus(String carrier, String trackingCode,
                                          String rawCarrierStatus, String source) {
        return shipmentRepository.findByCarrierAndTrackingCodeAndDeletedAtIsNull(carrier, trackingCode)
                .flatMap(shipment -> {
                    String mapped = mapCarrierStatus(ShipmentCarrier.valueOf(carrier), rawCarrierStatus);
                    return applyStatusUpdate(shipment, mapped, source);
                })
                .switchIfEmpty(Mono.fromRunnable(() ->
                        log.warn("Webhook for unknown tracking: carrier={}, code={}", carrier, trackingCode)))
                .then();
    }

    @Override
    public Mono<Void> syncAllActiveShipments() {
        String[] activeStatuses = {
                ShipmentStatus.CREATED.name(),
                ShipmentStatus.PICKED_UP.name(),
                ShipmentStatus.IN_TRANSIT.name(),
                ShipmentStatus.OUT_FOR_DELIVERY.name(),
                ShipmentStatus.FAILED_DELIVERY.name(),
                ShipmentStatus.RETURNING.name()
        };
        return shipmentRepository.findByStatusInAndDeletedAtIsNull(activeStatuses)
                .flatMap(shipment -> {
                    ShipmentCarrier carrier = ShipmentCarrier.valueOf(shipment.getCarrier());
                    ShipmentProvider provider = providers.get(carrier);
                    if (provider == null) {
                        log.warn("No provider for carrier {} on shipment {}", carrier, shipment.getId());
                        return Mono.empty();
                    }
                    return provider.getTracking(shipment.getTrackingCode())
                            .flatMap(tracking -> applyStatusUpdate(
                                    shipment,
                                    mapCarrierStatus(carrier, tracking.getCurrentStatus()),
                                    "Scheduler poll"))
                            .onErrorResume(e -> {
                                log.error("Failed to sync tracking for shipment {}: {}",
                                        shipment.getId(), e.getMessage());
                                return Mono.empty();
                            });
                }, 5)
                .then();
    }

    private Mono<Void> applyStatusUpdate(Shipment shipment, String newStatus, String source) {
        if (newStatus.equals(shipment.getStatus())) {
            return Mono.empty();
        }
        String prevStatus = shipment.getStatus();
        shipment.setStatus(newStatus);
        shipment.setUpdatedAt(OffsetDateTime.now());
        return shipmentRepository.save(shipment)
                .flatMap(saved -> appendHistory(saved.getId(), prevStatus, newStatus, source))
                .then();
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private ShipmentProvider resolveProvider(ShipmentCarrier carrier) {
        ShipmentProvider provider = providers.get(carrier);
        if (provider == null) {
            throw new AppException(ErrorCode.PLATFORM_NOT_SUPPORTED,
                    "No provider for carrier: " + carrier);
        }
        return provider;
    }

    private Mono<Void> verifyOrderOwnership(Order order, UUID userId) {
        return shopRepository.findById(order.getShopId())
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.SHOP_NOT_FOUND,
                        "Shop not found: " + order.getShopId())))
                .flatMap(shop -> {
                    if (!shop.getUserId().equals(userId)) {
                        return Mono.error(new AppException(ErrorCode.FORBIDDEN,
                                "You do not own this order"));
                    }
                    return Mono.empty();
                });
    }

    private Mono<Shipment> loadAndVerify(UUID shipmentId, UUID userId) {
        return shipmentRepository.findByIdAndDeletedAtIsNull(shipmentId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.SHIPMENT_NOT_FOUND,
                        "Shipment not found: " + shipmentId)))
                .flatMap(shipment -> shopRepository.findById(shipment.getShopId())
                        .switchIfEmpty(Mono.error(new AppException(ErrorCode.SHOP_NOT_FOUND,
                                "Shop not found")))
                        .flatMap(shop -> {
                            if (!shop.getUserId().equals(userId)) {
                                return Mono.error(new AppException(ErrorCode.FORBIDDEN,
                                        "You do not own this shipment"));
                            }
                            return Mono.just(shipment);
                        }));
    }

    private ShipmentOrder buildShipmentOrder(Order order, List<OrderItem> items,
                                              CreateShipmentRequest req) {
        List<ShipmentOrder.Item> shipItems = items.stream()
                .map(i -> ShipmentOrder.Item.builder()
                        .name(i.getProductName())
                        .sku(i.getPlatformSku())
                        .quantity(i.getQuantity())
                        .weight(100 * i.getQuantity())    // 100g default per unit
                        .build())
                .collect(Collectors.toList());

        return ShipmentOrder.builder()
                .platformOrderId(order.getPlatformOrderId())
                .recipientName(req.getRecipientName() != null
                        ? req.getRecipientName() : order.getBuyerName())
                .recipientPhone(req.getRecipientPhone() != null
                        ? req.getRecipientPhone() : order.getBuyerPhone())
                .recipientAddress(req.getRecipientAddress() != null
                        ? req.getRecipientAddress() : order.getShippingAddress())
                .recipientWard(req.getRecipientWard())
                .recipientDistrict(req.getRecipientDistrict())
                .recipientProvince(req.getRecipientProvince())
                .weight(req.getWeight())
                .length(req.getLength())
                .width(req.getWidth())
                .height(req.getHeight())
                .codAmount(req.getCodAmount())
                .items(shipItems)
                .note(req.getNote())
                .carrierOptions(Map.of(
                        "ghnServiceTypeId", req.getGhnServiceTypeId() != null ? req.getGhnServiceTypeId() : 2,
                        "ghnPaymentTypeId", req.getGhnPaymentTypeId() != null ? req.getGhnPaymentTypeId() : 1
                ))
                .build();
    }

    private Mono<Shipment> saveNewShipment(Order order, CreateShipmentRequest req,
                                            ShipmentCreationResult result) {
        Shipment shipment = Shipment.builder()
                .id(UUID.randomUUID())
                .orderId(order.getId())
                .shopId(order.getShopId())
                .carrier(req.getCarrier().name())
                .status(ShipmentStatus.CREATED.name())
                .trackingCode(result.getTrackingCode())
                .fee(result.getFee())
                .estimatedDelivery(result.getEstimatedDelivery())
                .note(req.getNote())
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();

        return shipmentRepository.save(shipment)
                .flatMap(saved -> appendHistory(saved.getId(), null,
                        ShipmentStatus.CREATED.name(), "Shipment created")
                        .thenReturn(saved));
    }

    private Mono<Void> appendHistory(UUID shipmentId, String from, String to, String description) {
        ShipmentStatusHistory entry = ShipmentStatusHistory.builder()
                .id(UUID.randomUUID())
                .shipmentId(shipmentId)
                .fromStatus(from)
                .toStatus(to)
                .description(description)
                .createdAt(OffsetDateTime.now())
                .build();
        return historyRepository.save(entry).then();
    }

    private String mapCarrierStatus(ShipmentCarrier carrier, String rawStatus) {
        if (rawStatus == null) return ShipmentStatus.IN_TRANSIT.name();
        return switch (carrier) {
            case GHN -> switch (rawStatus.toUpperCase()) {
                case "READY_TO_PICK"                     -> ShipmentStatus.CREATED.name();
                case "PICKING", "STORING", "TRANSPORTING" -> ShipmentStatus.PICKED_UP.name();
                case "DELIVERING"                         -> ShipmentStatus.OUT_FOR_DELIVERY.name();
                case "DELIVERED"                          -> ShipmentStatus.DELIVERED.name();
                case "DELIVERY_FAIL"                      -> ShipmentStatus.FAILED_DELIVERY.name();
                case "RETURN", "RETURN_TRANSPORTING"      -> ShipmentStatus.RETURNING.name();
                case "RETURNED"                           -> ShipmentStatus.RETURNED.name();
                case "CANCEL"                             -> ShipmentStatus.CANCELLED.name();
                default                                   -> ShipmentStatus.IN_TRANSIT.name();
            };
            case GHTK -> switch (rawStatus) {
                case "-1"  -> ShipmentStatus.CANCELLED.name();
                case "1"   -> ShipmentStatus.CREATED.name();
                case "2"   -> ShipmentStatus.PICKED_UP.name();
                case "3"   -> ShipmentStatus.IN_TRANSIT.name();
                case "5"   -> ShipmentStatus.DELIVERED.name();
                case "6"   -> ShipmentStatus.RETURNING.name();
                case "7"   -> ShipmentStatus.RETURNED.name();
                case "8"   -> ShipmentStatus.FAILED_DELIVERY.name();
                case "10"  -> ShipmentStatus.OUT_FOR_DELIVERY.name();
                default    -> ShipmentStatus.IN_TRANSIT.name();
            };
        };
    }
}
