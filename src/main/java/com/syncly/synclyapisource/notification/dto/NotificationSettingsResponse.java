package com.syncly.synclyapisource.notification.dto;

import com.syncly.synclyapisource.notification.entity.NotificationSettings;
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
public class NotificationSettingsResponse {

    private UUID id;
    private String channel;
    private String recipient;
    private boolean enabled;
    private OffsetDateTime updatedAt;

    public static NotificationSettingsResponse from(NotificationSettings settings) {
        return NotificationSettingsResponse.builder()
                .id(settings.getId())
                .channel(settings.getChannel())
                .recipient(settings.getRecipient())
                .enabled(settings.isEnabled())
                .updatedAt(settings.getUpdatedAt())
                .build();
    }
}
