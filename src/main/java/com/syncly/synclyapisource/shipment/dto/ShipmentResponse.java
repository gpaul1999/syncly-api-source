package com.syncly.synclyapisource.shipment.dto;

import com.syncly.synclyapisource.shipment.entity.Shipment;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShipmentResponse {

    private UUID id;
    private UUID orderId;
    private UUID shopId;
    private String carrier;
    private String status;
    private String trackingCode;
    private String labelUrl;
    private BigDecimal fee;
    private OffsetDateTime estimatedDelivery;
    private String note;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;

    public static ShipmentResponse from(Shipment shipment) {
        return ShipmentResponse.builder()
                .id(shipment.getId())
                .orderId(shipment.getOrderId())
                .shopId(shipment.getShopId())
                .carrier(shipment.getCarrier())
                .status(shipment.getStatus())
                .trackingCode(shipment.getTrackingCode())
                .labelUrl(shipment.getLabelUrl())
                .fee(shipment.getFee())
                .estimatedDelivery(shipment.getEstimatedDelivery())
                .note(shipment.getNote())
                .createdAt(shipment.getCreatedAt())
                .updatedAt(shipment.getUpdatedAt())
                .build();
    }
}
