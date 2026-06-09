package com.syncly.synclyapisource.notification.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OrderSyncMessage {
    /** Syncly internal shop UUID. Null when triggered from a webhook (resolved by consumer). */
    private UUID shopId;

    /** Platform-native shop identifier (e.g. Shopee shop_id, TikTok shop_id). */
    private String platformShopId;

    /** Platform name: SHOPEE or TIKTOK. */
    private String platform;

    private String platformOrderId;
    private String eventType;

    /** Back-reference to the webhook_events row so the consumer can mark it PROCESSED. */
    private UUID webhookEventId;
}
