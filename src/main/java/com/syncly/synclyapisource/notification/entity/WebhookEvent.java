package com.syncly.synclyapisource.notification.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Table("webhook_events")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WebhookEvent {

    @Id
    private UUID id;

    private String platform;
    private String eventType;
    private String eventId;
    private String shopId;
    private String payload;     // stored as text; DB column is JSONB — OK for writes via cast
    private String status;      // PENDING | PROCESSED | FAILED
    private int retryCount;
    private OffsetDateTime processedAt;
    private OffsetDateTime createdAt;
}
