package com.syncly.synclyapisource.order.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Table("orders")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Order {

    @Id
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
}
