package com.syncly.synclyapisource.shop.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties("app.platform.shopee")
public class ShopeeProperties {

    private String partnerId;
    private String partnerKey;
    private String redirectUrl;
    private String baseUrl = "https://partner.shopeemobile.com";
}
