package com.syncly.synclyapisource.notification.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class NotificationSettingsRequest {

    @NotBlank(message = "Recipient is required")
    private String recipient;

    private boolean enabled = true;
}
