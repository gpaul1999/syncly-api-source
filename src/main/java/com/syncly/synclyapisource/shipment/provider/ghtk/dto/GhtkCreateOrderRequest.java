package com.syncly.synclyapisource.shipment.provider.ghtk.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class GhtkCreateOrderRequest {

    @JsonProperty("order")
    private GhtkOrder order;

    @JsonProperty("products")
    private List<GhtkProduct> products;

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GhtkOrder {

        @JsonProperty("id")
        private String id;

        @JsonProperty("pick_name")
        private String pickName;

        @JsonProperty("pick_address")
        private String pickAddress;

        @JsonProperty("pick_province")
        private String pickProvince;

        @JsonProperty("pick_district")
        private String pickDistrict;

        @JsonProperty("pick_tel")
        private String pickTel;

        @JsonProperty("name")
        private String name;

        @JsonProperty("address")
        private String address;

        @JsonProperty("province")
        private String province;

        @JsonProperty("district")
        private String district;

        @JsonProperty("ward")
        private String ward;

        @JsonProperty("tel")
        private String tel;

        @JsonProperty("note")
        private String note;

        @JsonProperty("value")
        private int value;

        @JsonProperty("pick_money")
        private int pickMoney;

        @JsonProperty("weight")
        private int weight;

        @JsonProperty("is_freeship")
        private int isFreeship;

        @JsonProperty("transport")
        private String transport;    // "road" or "fly"
    }

    @Data
    @Builder
    @NoArgsConstructor
    @AllArgsConstructor
    public static class GhtkProduct {

        @JsonProperty("name")
        private String name;

        @JsonProperty("weight")
        private double weight;    // kg

        @JsonProperty("quantity")
        private int quantity;

        @JsonProperty("product_code")
        private String productCode;
    }
}
