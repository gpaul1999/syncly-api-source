package com.syncly.synclyapisource.platform.dto;

import com.syncly.synclyapisource.order.enums.OrderStatus;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlatformOrder {
    private String platformOrderId;
    private String platformStatus;      // raw status string from platform
    private OrderStatus synclyStatus;   // mapped Syncly enum
    private BigDecimal totalAmount;
    private String currency;
    private String buyerName;
    private String buyerPhone;
    private String shippingAddress;
    private String paymentMethod;
    private String note;
    private OffsetDateTime platformCreatedAt;
    private List<PlatformOrderItem> items;
}
