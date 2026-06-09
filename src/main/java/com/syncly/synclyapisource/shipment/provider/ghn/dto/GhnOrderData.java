package com.syncly.synclyapisource.shipment.provider.ghn.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;

@Data
public class GhnOrderData {

    @JsonProperty("order_code")
    private String orderCode;

    @JsonProperty("total_fee")
    private int totalFee;

    @JsonProperty("expected_delivery_time")
    private String expectedDeliveryTime;

    @JsonProperty("status")
    private String status;

    @JsonProperty("log")
    private List<GhnLogEntry> log;

    @Data
    public static class GhnLogEntry {

        @JsonProperty("status")
        private String status;

        @JsonProperty("updated_date")
        private String updatedDate;

        @JsonProperty("location")
        private String location;
    }
}
