package com.syncly.synclyapisource.order.dto;

import com.syncly.synclyapisource.order.entity.Order;
import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Data
@Builder
public class OrderResponse {
    private UUID id;
    private UUID shopId;
    private String platformOrderId;
    private String status;
    private BigDecimal totalAmount;
    private String currency;
    private String buyerName;
    private String buyerPhone;
    private String shippingAddress;
    private String paymentMethod;
    private String note;
    private OffsetDateTime platformCreatedAt;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private List<OrderItemResponse> items;

    public static OrderResponse from(Order order, List<OrderItemResponse> items) {
        return OrderResponse.builder()
                .id(order.getId())
                .shopId(order.getShopId())
                .platformOrderId(order.getPlatformOrderId())
                .status(order.getStatus())
                .totalAmount(order.getTotalAmount())
                .currency(order.getCurrency())
                .buyerName(order.getBuyerName())
                .buyerPhone(order.getBuyerPhone())
                .shippingAddress(order.getShippingAddress())
                .paymentMethod(order.getPaymentMethod())
                .note(order.getNote())
                .platformCreatedAt(order.getPlatformCreatedAt())
                .createdAt(order.getCreatedAt())
                .updatedAt(order.getUpdatedAt())
                .items(items)
                .build();
    }
}
