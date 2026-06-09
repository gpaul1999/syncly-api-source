package com.syncly.synclyapisource.shop.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Table("shops")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class Shop {

    @Id
    private UUID id;
    private UUID userId;
    private String platform;         // Platform enum stored as string
    private String platformShopId;
    private String shopName;
    private String accessToken;      // AES-256 encrypted at service layer
    private String refreshToken;     // AES-256 encrypted at service layer
    private String shopCipher;       // TikTok only
    private OffsetDateTime tokenExpiresAt;
    private String status;           // ACTIVE | EXPIRED | REVOKED
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private OffsetDateTime deletedAt;
}
