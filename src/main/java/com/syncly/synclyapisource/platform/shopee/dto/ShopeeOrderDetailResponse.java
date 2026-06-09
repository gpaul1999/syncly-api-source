package com.syncly.synclyapisource.platform.shopee.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class ShopeeOrderDetailResponse {

    private String error;
    private String message;

    @JsonProperty("request_id")
    private String requestId;

    private Response response;

    @Data
    public static class Response {
        @JsonProperty("order_list")
        private List<OrderDetail> orderList;
    }

    @Data
    public static class OrderDetail {

        @JsonProperty("order_sn")
        private String orderSn;

        @JsonProperty("order_status")
        private String orderStatus;

        @JsonProperty("total_amount")
        private BigDecimal totalAmount;

        private String currency;

        @JsonProperty("create_time")
        private long createTime;       // unix timestamp seconds

        @JsonProperty("payment_method")
        private String paymentMethod;

        private String note;

        @JsonProperty("recipient_address")
        private RecipientAddress recipientAddress;

        @JsonProperty("item_list")
        private List<ItemEntry> itemList;
    }

    @Data
    public static class RecipientAddress {
        private String name;
        private String phone;

        @JsonProperty("full_address")
        private String fullAddress;
    }

    @Data
    public static class ItemEntry {
        @JsonProperty("item_id")
        private long itemId;

        @JsonProperty("item_sku")
        private String itemSku;

        @JsonProperty("item_name")
        private String itemName;

        @JsonProperty("model_quantity_purchased")
        private int modelQuantityPurchased;

        @JsonProperty("model_discounted_price")
        private BigDecimal modelDiscountedPrice;
    }

    public boolean isSuccess() {
        return error == null || error.isBlank();
    }
}
