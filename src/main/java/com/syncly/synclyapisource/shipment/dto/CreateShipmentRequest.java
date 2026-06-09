package com.syncly.synclyapisource.shipment.dto;

import com.syncly.synclyapisource.shipment.enums.ShipmentCarrier;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.UUID;

@Data
public class CreateShipmentRequest {

    @NotNull(message = "Order ID is required")
    private UUID orderId;

    @NotNull(message = "Carrier is required")
    private ShipmentCarrier carrier;

    // Recipient — optional overrides (defaults from order if not provided)
    private String recipientName;
    private String recipientPhone;
    private String recipientAddress;
    private String recipientWard;
    private String recipientDistrict;
    private String recipientProvince;

    // Package dimensions
    @Min(value = 1, message = "Weight must be at least 1g")
    private int weight = 500;    // grams

    @Min(value = 1, message = "Length must be at least 1cm")
    private int length = 20;     // cm

    @Min(value = 1, message = "Width must be at least 1cm")
    private int width = 15;      // cm

    @Min(value = 1, message = "Height must be at least 1cm")
    private int height = 10;     // cm

    // COD amount (0 = no COD)
    private BigDecimal codAmount = BigDecimal.ZERO;

    // GHN-specific: 2 = E-Commerce, 5 = Express, 53 = Standard
    private Integer ghnServiceTypeId = 2;

    // GHN-specific: 1 = seller pays, 2 = buyer pays
    private Integer ghnPaymentTypeId = 1;

    private String note;
}
