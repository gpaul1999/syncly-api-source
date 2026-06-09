package com.syncly.synclyapisource.platform.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShopCredentials {
    private String accessToken;     // decrypted
    private String platformShopId;
    private String shopCipher;      // TikTok only, null for Shopee
}
