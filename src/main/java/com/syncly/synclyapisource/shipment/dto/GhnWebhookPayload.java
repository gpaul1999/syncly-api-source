package com.syncly.synclyapisource.shipment.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class GhnWebhookPayload {

    @JsonProperty("ShopID")
    private Long shopId;

    @JsonProperty("ClientOrderCode")
    private String clientOrderCode;

    @JsonProperty("OrderCode")
    private String orderCode;

    @JsonProperty("Status")
    private String status;

    @JsonProperty("ExplanatoryStatus")
    private String explanatoryStatus;

    @JsonProperty("Time")
    private Long time;
}
