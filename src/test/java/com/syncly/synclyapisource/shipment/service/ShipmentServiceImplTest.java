package com.syncly.synclyapisource.shipment.service;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.order.entity.Order;
import com.syncly.synclyapisource.order.entity.OrderItem;
import com.syncly.synclyapisource.order.repository.OrderItemRepository;
import com.syncly.synclyapisource.order.repository.OrderRepository;
import com.syncly.synclyapisource.shipment.dto.CreateShipmentRequest;
import com.syncly.synclyapisource.shipment.dto.ShipmentCreationResult;
import com.syncly.synclyapisource.shipment.dto.TrackingResponse;
import com.syncly.synclyapisource.shipment.entity.Shipment;
import com.syncly.synclyapisource.shipment.entity.ShipmentStatusHistory;
import com.syncly.synclyapisource.shipment.enums.ShipmentCarrier;
import com.syncly.synclyapisource.shipment.enums.ShipmentStatus;
import com.syncly.synclyapisource.shipment.provider.ShipmentProvider;
import com.syncly.synclyapisource.shipment.repository.ShipmentRepository;
import com.syncly.synclyapisource.shipment.repository.ShipmentStatusHistoryRepository;
import com.syncly.synclyapisource.shipment.service.impl.ShipmentServiceImpl;
import com.syncly.synclyapisource.shop.entity.Shop;
import com.syncly.synclyapisource.shop.repository.ShopRepository;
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
class ShipmentServiceImplTest {

    @Mock private ShipmentRepository               shipmentRepository;
    @Mock private ShipmentStatusHistoryRepository  historyRepository;
    @Mock private OrderRepository                  orderRepository;
    @Mock private OrderItemRepository              orderItemRepository;
    @Mock private ShopRepository                   shopRepository;
    @Mock private ShipmentProvider                 ghnProvider;

    private ShipmentServiceImpl service;

    private final UUID userId     = UUID.randomUUID();
    private final UUID shopId     = UUID.randomUUID();
    private final UUID orderId    = UUID.randomUUID();
    private final UUID shipmentId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(ghnProvider.getCarrier()).thenReturn(ShipmentCarrier.GHN);
        service = new ShipmentServiceImpl(
                shipmentRepository, historyRepository,
                orderRepository, orderItemRepository,
                shopRepository, List.of(ghnProvider));
    }

    // ── createShipment ────────────────────────────────────────────────────────

    @Test
    void createShipment_success_savesShipmentAndHistory() {
        Order order = order(orderId, shopId);
        OrderItem item = orderItem(orderId);
        ShipmentCreationResult result = ShipmentCreationResult.builder()
                .trackingCode("GHN-123456")
                .fee(BigDecimal.valueOf(35000))
                .build();

        when(orderRepository.findById(orderId)).thenReturn(Mono.just(order));
        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop(shopId, userId)));
        when(shipmentRepository.findByOrderIdAndDeletedAtIsNull(orderId)).thenReturn(Mono.empty());
        when(orderItemRepository.findByOrderId(orderId)).thenReturn(Flux.just(item));
        when(ghnProvider.createShipment(any())).thenReturn(Mono.just(result));
        when(shipmentRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));
        when(historyRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));

        CreateShipmentRequest req = createRequest(orderId, ShipmentCarrier.GHN);

        StepVerifier.create(service.createShipment(userId, req))
                .assertNext(r -> {
                    assertThat(r.getTrackingCode()).isEqualTo("GHN-123456");
                    assertThat(r.getCarrier()).isEqualTo("GHN");
                    assertThat(r.getStatus()).isEqualTo("CREATED");
                })
                .verifyComplete();

        verify(shipmentRepository).save(any());
        verify(historyRepository).save(any());
    }

    @Test
    void createShipment_orderNotFound_throwsOrderNotFound() {
        when(orderRepository.findById(orderId)).thenReturn(Mono.empty());

        StepVerifier.create(service.createShipment(userId, createRequest(orderId, ShipmentCarrier.GHN)))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.ORDER_NOT_FOUND)
                .verify();
    }

    @Test
    void createShipment_alreadyExists_throwsShipmentAlreadyExists() {
        Order order = order(orderId, shopId);
        Shipment existing = shipment(shipmentId, orderId, shopId, "CREATED");

        when(orderRepository.findById(orderId)).thenReturn(Mono.just(order));
        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop(shopId, userId)));
        when(shipmentRepository.findByOrderIdAndDeletedAtIsNull(orderId))
                .thenReturn(Mono.just(existing));

        StepVerifier.create(service.createShipment(userId, createRequest(orderId, ShipmentCarrier.GHN)))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.SHIPMENT_ALREADY_EXISTS)
                .verify();
    }

    @Test
    void createShipment_notOrderOwner_throwsForbidden() {
        Order order = order(orderId, shopId);
        UUID otherUserId = UUID.randomUUID();

        when(orderRepository.findById(orderId)).thenReturn(Mono.just(order));
        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop(shopId, otherUserId)));

        StepVerifier.create(service.createShipment(userId, createRequest(orderId, ShipmentCarrier.GHN)))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.FORBIDDEN)
                .verify();
    }

    // ── cancelShipment ────────────────────────────────────────────────────────

    @Test
    void cancelShipment_inCreatedStatus_cancelsAndSavesHistory() {
        Shipment shipment = shipment(shipmentId, orderId, shopId, "CREATED");

        when(shipmentRepository.findByIdAndDeletedAtIsNull(shipmentId)).thenReturn(Mono.just(shipment));
        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop(shopId, userId)));
        when(ghnProvider.cancelShipment("GHN-001")).thenReturn(Mono.empty());
        when(shipmentRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));
        when(historyRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));

        StepVerifier.create(service.cancelShipment(shipmentId, userId))
                .assertNext(r -> assertThat(r.getStatus()).isEqualTo("CANCELLED"))
                .verifyComplete();
    }

    @Test
    void cancelShipment_inPickedUpStatus_cancels() {
        Shipment shipment = shipment(shipmentId, orderId, shopId, "PICKED_UP");

        when(shipmentRepository.findByIdAndDeletedAtIsNull(shipmentId)).thenReturn(Mono.just(shipment));
        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop(shopId, userId)));
        when(ghnProvider.cancelShipment("GHN-001")).thenReturn(Mono.empty());
        when(shipmentRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));
        when(historyRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));

        StepVerifier.create(service.cancelShipment(shipmentId, userId))
                .assertNext(r -> assertThat(r.getStatus()).isEqualTo("CANCELLED"))
                .verifyComplete();
    }

    @Test
    void cancelShipment_inDeliveredStatus_throwsShipmentCannotCancel() {
        Shipment shipment = shipment(shipmentId, orderId, shopId, "DELIVERED");

        when(shipmentRepository.findByIdAndDeletedAtIsNull(shipmentId)).thenReturn(Mono.just(shipment));
        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop(shopId, userId)));

        StepVerifier.create(service.cancelShipment(shipmentId, userId))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.SHIPMENT_CANNOT_CANCEL)
                .verify();
    }

    // ── syncTracking ──────────────────────────────────────────────────────────

    @Test
    void syncTracking_statusChanged_updatesShipmentAndSavesHistory() {
        Shipment shipment = shipment(shipmentId, orderId, shopId, "CREATED");
        TrackingResponse tracking = TrackingResponse.builder()
                .trackingCode("GHN-001")
                .currentStatus("DELIVERING")
                .build();

        when(shipmentRepository.findByIdAndDeletedAtIsNull(shipmentId)).thenReturn(Mono.just(shipment));
        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop(shopId, userId)));
        when(ghnProvider.getTracking("GHN-001")).thenReturn(Mono.just(tracking));
        when(shipmentRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));
        when(historyRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));

        StepVerifier.create(service.syncTracking(shipmentId, userId))
                .assertNext(r -> assertThat(r.getStatus()).isEqualTo("OUT_FOR_DELIVERY"))
                .verifyComplete();

        verify(historyRepository).save(argThat(h ->
                "CREATED".equals(h.getFromStatus()) && "OUT_FOR_DELIVERY".equals(h.getToStatus())));
    }

    @Test
    void syncTracking_statusUnchanged_noSaveOccurs() {
        Shipment shipment = shipment(shipmentId, orderId, shopId, "CREATED");
        TrackingResponse tracking = TrackingResponse.builder()
                .trackingCode("GHN-001")
                .currentStatus("READY_TO_PICK")   // maps to CREATED
                .build();

        when(shipmentRepository.findByIdAndDeletedAtIsNull(shipmentId)).thenReturn(Mono.just(shipment));
        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop(shopId, userId)));
        when(ghnProvider.getTracking("GHN-001")).thenReturn(Mono.just(tracking));

        StepVerifier.create(service.syncTracking(shipmentId, userId))
                .assertNext(r -> assertThat(r.getStatus()).isEqualTo("CREATED"))
                .verifyComplete();

        verify(shipmentRepository, never()).save(any());
        verifyNoInteractions(historyRepository);
    }

    // ── getLabelUrl ───────────────────────────────────────────────────────────

    @Test
    void getLabelUrl_cachedUrl_returnsWithoutCallingProvider() {
        Shipment shipment = shipment(shipmentId, orderId, shopId, "CREATED");
        shipment.setLabelUrl("https://cdn.ghn.vn/label/GHN-001.pdf");

        when(shipmentRepository.findByIdAndDeletedAtIsNull(shipmentId)).thenReturn(Mono.just(shipment));
        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop(shopId, userId)));

        StepVerifier.create(service.getLabelUrl(shipmentId, userId))
                .assertNext(url -> assertThat(url).contains("GHN-001.pdf"))
                .verifyComplete();

        verify(ghnProvider, never()).getLabelUrl(any());
    }

    @Test
    void getLabelUrl_noCache_callsProviderAndCachesResult() {
        Shipment shipment = shipment(shipmentId, orderId, shopId, "CREATED");

        when(shipmentRepository.findByIdAndDeletedAtIsNull(shipmentId)).thenReturn(Mono.just(shipment));
        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop(shopId, userId)));
        when(ghnProvider.getLabelUrl("GHN-001")).thenReturn(Mono.just("https://label.url"));
        when(shipmentRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));

        StepVerifier.create(service.getLabelUrl(shipmentId, userId))
                .assertNext(url -> assertThat(url).isEqualTo("https://label.url"))
                .verifyComplete();

        verify(shipmentRepository).save(argThat(s -> "https://label.url".equals(s.getLabelUrl())));
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private Order order(UUID id, UUID shopId) {
        return Order.builder()
                .id(id)
                .shopId(shopId)
                .platformOrderId("ORDER-001")
                .status("CONFIRMED")
                .totalAmount(BigDecimal.valueOf(200000))
                .currency("VND")
                .buyerName("Nguyen Van A")
                .buyerPhone("0901234567")
                .shippingAddress("123 Street, Ward 1, District 1, TP.HCM")
                .build();
    }

    private OrderItem orderItem(UUID orderId) {
        return OrderItem.builder()
                .id(UUID.randomUUID())
                .orderId(orderId)
                .platformSku("SKU-001")
                .productName("T-Shirt")
                .quantity(2)
                .unitPrice(BigDecimal.valueOf(100000))
                .totalPrice(BigDecimal.valueOf(200000))
                .build();
    }

    private Shipment shipment(UUID id, UUID orderId, UUID shopId, String status) {
        return Shipment.builder()
                .id(id)
                .orderId(orderId)
                .shopId(shopId)
                .carrier("GHN")
                .status(status)
                .trackingCode("GHN-001")
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();
    }

    private Shop shop(UUID id, UUID userId) {
        return Shop.builder()
                .id(id)
                .userId(userId)
                .platform("SHOPEE")
                .build();
    }

    private CreateShipmentRequest createRequest(UUID orderId, ShipmentCarrier carrier) {
        CreateShipmentRequest req = new CreateShipmentRequest();
        req.setOrderId(orderId);
        req.setCarrier(carrier);
        req.setWeight(500);
        req.setLength(20);
        req.setWidth(15);
        req.setHeight(10);
        return req;
    }
}
