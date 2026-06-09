package com.syncly.synclyapisource.notification.service;

import com.syncly.synclyapisource.notification.dto.NotificationPayload;
import com.syncly.synclyapisource.notification.enums.NotificationEvent;
import com.syncly.synclyapisource.order.entity.Order;
import com.syncly.synclyapisource.shop.repository.ShopRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
@Slf4j
public class NotificationEventHandler {

    private final NotificationService notificationService;
    private final ShopRepository shopRepository;

    public Mono<Void> onNewOrder(Order order) {
        return shopRepository.findById(order.getShopId())
                .flatMap(shop -> {
                    String buyer = order.getBuyerName() != null ? order.getBuyerName() : "Khách hàng";
                    NotificationPayload payload = NotificationPayload.builder()
                            .event(NotificationEvent.ORDER_CREATED)
                            .title("Đơn hàng mới")
                            .body("Đơn #" + order.getPlatformOrderId()
                                    + " - " + order.getTotalAmount() + " " + order.getCurrency()
                                    + " từ " + buyer)
                            .relatedId(order.getId())
                            .build();
                    return notificationService.sendToUser(shop.getUserId(), payload);
                })
                .onErrorResume(e -> {
                    log.warn("New order notification failed for order {}: {}", order.getId(), e.getMessage());
                    return Mono.empty();
                });
    }

    public Mono<Void> onStatusChanged(Order order, String newStatus) {
        return shopRepository.findById(order.getShopId())
                .flatMap(shop -> {
                    NotificationEvent event = mapStatusToEvent(newStatus);
                    if (event == null) return Mono.empty();
                    NotificationPayload payload = NotificationPayload.builder()
                            .event(event)
                            .title("Cập nhật đơn hàng")
                            .body("Đơn #" + order.getPlatformOrderId()
                                    + " → " + mapStatusToLabel(newStatus))
                            .relatedId(order.getId())
                            .build();
                    return notificationService.sendToUser(shop.getUserId(), payload);
                })
                .onErrorResume(e -> {
                    log.warn("Status change notification failed for order {}: {}", order.getId(), e.getMessage());
                    return Mono.empty();
                });
    }

    private NotificationEvent mapStatusToEvent(String status) {
        return switch (status) {
            case "CONFIRMED"  -> NotificationEvent.ORDER_CONFIRMED;
            case "SHIPPING"   -> NotificationEvent.ORDER_SHIPPING;
            case "DELIVERED"  -> NotificationEvent.ORDER_DELIVERED;
            case "CANCELLED"  -> NotificationEvent.ORDER_CANCELLED;
            case "RETURNING"  -> NotificationEvent.ORDER_RETURNING;
            default           -> null;
        };
    }

    private String mapStatusToLabel(String status) {
        return switch (status) {
            case "CONFIRMED"  -> "Đã xác nhận";
            case "SHIPPING"   -> "Đang giao hàng";
            case "DELIVERED"  -> "Đã giao thành công";
            case "CANCELLED"  -> "Đã hủy";
            case "RETURNING"  -> "Đang hoàn hàng";
            default           -> status;
        };
    }
}
