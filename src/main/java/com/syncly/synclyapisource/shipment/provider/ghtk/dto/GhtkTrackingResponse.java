package com.syncly.synclyapisource.shipment.provider.ghtk.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;

@Data
public class GhtkTrackingResponse {

    @JsonProperty("success")
    private boolean success;

    @JsonProperty("message")
    private String message;

    @JsonProperty("order")
    private GhtkOrderInfo order;

    @Data
    public static class GhtkOrderInfo {

        @JsonProperty("label_id")
        private String labelId;

        @JsonProperty("status_id")
        private String statusId;

        @JsonProperty("status")
        private String status;

        @JsonProperty("list_pick_work_flows")
        private List<GhtkWorkflow> listPickWorkFlows;
    }

    @Data
    public static class GhtkWorkflow {

        @JsonProperty("status_id")
        private String statusId;

        @JsonProperty("name")
        private String name;

        @JsonProperty("time")
        private String time;

        @JsonProperty("partner_name")
        private String partnerName;
    }
}
