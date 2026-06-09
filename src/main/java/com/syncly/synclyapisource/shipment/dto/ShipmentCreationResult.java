package com.syncly.synclyapisource.shipment.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShipmentCreationResult {

    private String trackingCode;
    private BigDecimal fee;
    private OffsetDateTime estimatedDelivery;
}
