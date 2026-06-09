package com.syncly.synclyapisource.notification.service;

import com.syncly.synclyapisource.order.entity.Order;
import com.syncly.synclyapisource.shop.entity.Shop;
import com.syncly.synclyapisource.shop.repository.ShopRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationEventHandlerTest {

    @Mock private NotificationService notificationService;
    @Mock private ShopRepository      shopRepository;

    @InjectMocks private NotificationEventHandler handler;

    private final UUID userId = UUID.randomUUID();
    private final UUID shopId = UUID.randomUUID();

    // ── onNewOrder ────────────────────────────────────────────────────────────

    @Test
    void onNewOrder_loadsShopOwnerAndSendsOrderCreatedNotification() {
        Order order = order(shopId, "ORDER-001", "PENDING");
        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop(shopId, userId)));
        when(notificationService.sendToUser(eq(userId), any())).thenReturn(Mono.empty());

        StepVerifier.create(handler.onNewOrder(order))
                .verifyComplete();

        verify(notificationService).sendToUser(eq(userId), argThat(p ->
                p.getTitle().equals("Đơn hàng mới") &&
                p.getBody().contains("ORDER-001")));
    }

    @Test
    void onNewOrder_shopNotFound_completesWithoutError() {
        Order order = order(shopId, "ORDER-001", "PENDING");
        when(shopRepository.findById(shopId)).thenReturn(Mono.empty());

        StepVerifier.create(handler.onNewOrder(order))
                .verifyComplete();

        verifyNoInteractions(notificationService);
    }

    @Test
    void onNewOrder_notificationServiceFails_completesWithoutError() {
        Order order = order(shopId, "ORDER-002", "PENDING");
        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop(shopId, userId)));
        when(notificationService.sendToUser(eq(userId), any()))
                .thenReturn(Mono.error(new RuntimeException("send failed")));

        StepVerifier.create(handler.onNewOrder(order))
                .verifyComplete();
    }

    // ── onStatusChanged ───────────────────────────────────────────────────────

    @Test
    void onStatusChanged_CONFIRMED_sendsConfirmedNotification() {
        Order order = order(shopId, "ORDER-003", "CONFIRMED");
        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop(shopId, userId)));
        when(notificationService.sendToUser(eq(userId), any())).thenReturn(Mono.empty());

        StepVerifier.create(handler.onStatusChanged(order, "CONFIRMED"))
                .verifyComplete();

        verify(notificationService).sendToUser(eq(userId), argThat(p ->
                p.getBody().contains("Đã xác nhận")));
    }

    @Test
    void onStatusChanged_DELIVERED_sendsDeliveredNotification() {
        Order order = order(shopId, "ORDER-004", "DELIVERED");
        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop(shopId, userId)));
        when(notificationService.sendToUser(eq(userId), any())).thenReturn(Mono.empty());

        StepVerifier.create(handler.onStatusChanged(order, "DELIVERED"))
                .verifyComplete();

        verify(notificationService).sendToUser(eq(userId), argThat(p ->
                p.getBody().contains("Đã giao thành công")));
    }

    @Test
    void onStatusChanged_PENDING_noEventMapped_doesNotSend() {
        Order order = order(shopId, "ORDER-005", "PENDING");
        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop(shopId, userId)));

        StepVerifier.create(handler.onStatusChanged(order, "PENDING"))
                .verifyComplete();

        verifyNoInteractions(notificationService);
    }

    @Test
    void onStatusChanged_CANCELLED_sendsCancelledNotification() {
        Order order = order(shopId, "ORDER-006", "CANCELLED");
        when(shopRepository.findById(shopId)).thenReturn(Mono.just(shop(shopId, userId)));
        when(notificationService.sendToUser(eq(userId), any())).thenReturn(Mono.empty());

        StepVerifier.create(handler.onStatusChanged(order, "CANCELLED"))
                .verifyComplete();

        verify(notificationService).sendToUser(eq(userId), argThat(p ->
                p.getBody().contains("Đã hủy")));
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private Order order(UUID shopId, String platformOrderId, String status) {
        return Order.builder()
                .id(UUID.randomUUID())
                .shopId(shopId)
                .platformOrderId(platformOrderId)
                .status(status)
                .totalAmount(BigDecimal.valueOf(99000))
                .currency("VND")
                .buyerName("Nguyen Van Test")
                .build();
    }

    private Shop shop(UUID id, UUID userId) {
        return Shop.builder()
                .id(id)
                .userId(userId)
                .platform("SHOPEE")
                .shopName("Test Shop")
                .build();
    }
}
