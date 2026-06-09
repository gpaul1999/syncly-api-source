package com.syncly.synclyapisource.platform.tiktok.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.Data;

import java.util.List;

@Data
@JsonIgnoreProperties(ignoreUnknown = true)
public class TiktokTokenResponse {

    @JsonProperty("code")
    private int code;

    @JsonProperty("message")
    private String message;

    @JsonProperty("request_id")
    private String requestId;

    @JsonProperty("data")
    private TokenData data;

    public boolean isSuccess() {
        return code == 0 && data != null;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TokenData {

        @JsonProperty("access_token")
        private String accessToken;

        @JsonProperty("access_token_expire_in")
        private long accessTokenExpireIn;

        @JsonProperty("refresh_token")
        private String refreshToken;

        @JsonProperty("refresh_token_expire_in")
        private long refreshTokenExpireIn;

        @JsonProperty("open_id")
        private String openId;

        @JsonProperty("seller_name")
        private String sellerName;

        @JsonProperty("authorized_shops")
        private List<AuthorizedShop> authorizedShops;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class AuthorizedShop {

        @JsonProperty("shop_id")
        private String shopId;

        @JsonProperty("shop_name")
        private String shopName;

        @JsonProperty("shop_cipher")
        private String shopCipher;

        @JsonProperty("region")
        private String region;
    }
}
