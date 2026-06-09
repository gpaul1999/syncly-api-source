package com.syncly.synclyapisource.platform.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PlatformTokenData {

    private String accessToken;
    private String refreshToken;
    private String shopCipher;      // TikTok only — required in every API call
    private String platformShopId;
    private String shopName;
    private long expiresIn;         // seconds
    private OffsetDateTime expiresAt;
}
