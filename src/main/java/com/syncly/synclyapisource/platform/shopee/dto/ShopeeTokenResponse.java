package com.syncly.synclyapisource.platform.shopee.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class ShopeeTokenResponse {

    @JsonProperty("access_token")
    private String accessToken;

    @JsonProperty("refresh_token")
    private String refreshToken;

    @JsonProperty("expire_in")
    private long expireIn;

    @JsonProperty("shop_id")
    private Long shopId;

    @JsonProperty("merchant_id")
    private Long merchantId;

    @JsonProperty("error")
    private String error;

    @JsonProperty("message")
    private String message;

    @JsonProperty("request_id")
    private String requestId;

    public boolean isSuccess() {
        return (error == null || error.isBlank()) && accessToken != null;
    }
}
