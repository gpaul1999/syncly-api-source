package com.syncly.synclyapisource.shipment.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
public class GhtkWebhookPayload {

    @JsonProperty("partner_id")
    private String partnerId;

    @JsonProperty("label_id")
    private String labelId;

    @JsonProperty("status_id")
    private String statusId;

    @JsonProperty("action_time")
    private String actionTime;

    @JsonProperty("reason")
    private String reason;
}
