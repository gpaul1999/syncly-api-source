package com.syncly.synclyapisource.shipment.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShipmentOrder {

    private String platformOrderId;
    private String recipientName;
    private String recipientPhone;
    private String recipientAddress;
    private String recipientWard;
    private String recipientDistrict;
    private String recipientProvince;

    private int weight;    // grams
    private int length;    // cm
    private int width;     // cm
    private int height;    // cm

    private BigDecimal codAmount;
    private List<Item> items;
    private String note;

    // Carrier-specific settings (serviceTypeId, paymentTypeId, etc.)
    private Map<String, Object> carrierOptions;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class Item {
        private String name;
        private String sku;
        private int quantity;
        private int weight;    // grams
    }
}
