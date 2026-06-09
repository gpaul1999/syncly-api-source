package com.syncly.synclyapisource.shop.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties("app.platform.tiktok")
public class TiktokProperties {

    private String appKey;
    private String appSecret;
    private String redirectUrl;
    private String authBaseUrl = "https://partner.tiktokshop.com";
    private String apiBaseUrl  = "https://auth.tiktok-shops.com";
}
