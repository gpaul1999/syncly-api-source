package com.syncly.synclyapisource.shipment.provider.ghtk.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class GhtkApiResponse {

    @JsonProperty("success")
    private boolean success;

    @JsonProperty("message")
    private String message;

    @JsonProperty("order")
    private GhtkOrderData order;

    @Data
    public static class GhtkOrderData {

        @JsonProperty("label")
        private String label;

        @JsonProperty("fee")
        private int fee;

        @JsonProperty("estimated_deliver_time")
        private String estimatedDeliverTime;

        @JsonProperty("status_id")
        private String statusId;
    }
}
