package com.syncly.synclyapisource.platform.shopee.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;

@Data
public class ShopeeOrderListResponse {

    private String error;
    private String message;

    @JsonProperty("request_id")
    private String requestId;

    private Response response;

    @Data
    public static class Response {
        @JsonProperty("order_list")
        private List<OrderEntry> orderList;

        private boolean more;

        @JsonProperty("next_cursor")
        private String nextCursor;
    }

    @Data
    public static class OrderEntry {
        @JsonProperty("order_sn")
        private String orderSn;

        @JsonProperty("order_status")
        private String orderStatus;
    }

    public boolean isSuccess() {
        return error == null || error.isBlank();
    }
}
