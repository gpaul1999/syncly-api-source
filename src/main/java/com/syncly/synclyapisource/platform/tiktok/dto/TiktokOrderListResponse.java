package com.syncly.synclyapisource.platform.tiktok.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

@Data
public class TiktokOrderListResponse {

    private int code;
    private String message;
    private OrderListData data;

    @Data
    public static class OrderListData {
        private List<Order> orders;

        @JsonProperty("total_count")
        private int totalCount;

        @JsonProperty("next_page_token")
        private String nextPageToken;
    }

    @Data
    public static class Order {
        private String id;
        private String status;

        @JsonProperty("total_amount")
        private String totalAmount;

        private String currency;

        @JsonProperty("create_time")
        private long createTime;

        @JsonProperty("payment_method_name")
        private String paymentMethodName;

        private String note;

        @JsonProperty("recipient_address")
        private RecipientAddress recipientAddress;

        @JsonProperty("line_items")
        private List<LineItem> lineItems;
    }

    @Data
    public static class RecipientAddress {
        private String name;

        @JsonProperty("phone_number")
        private String phoneNumber;

        @JsonProperty("full_address")
        private String fullAddress;
    }

    @Data
    public static class LineItem {
        @JsonProperty("product_id")
        private String productId;

        @JsonProperty("sku_id")
        private String skuId;

        @JsonProperty("product_name")
        private String productName;

        private int quantity;

        @JsonProperty("sale_price")
        private BigDecimal salePrice;
    }

    public boolean isSuccess() {
        return code == 0;
    }
}
