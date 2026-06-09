package com.syncly.synclyapisource.shop.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ShopResponse {

    private UUID id;
    private String platform;
    private String platformShopId;
    private String shopName;
    private String status;
    private OffsetDateTime tokenExpiresAt;
    private OffsetDateTime createdAt;
}
