package com.syncly.synclyapisource.notification.dto;

import com.syncly.synclyapisource.notification.enums.NotificationEvent;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationPayload {
    private NotificationEvent event;
    private String title;
    private String body;
    private UUID relatedId;
}
