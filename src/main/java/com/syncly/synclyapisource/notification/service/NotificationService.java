package com.syncly.synclyapisource.notification.service;

import com.syncly.synclyapisource.notification.dto.NotificationPayload;
import com.syncly.synclyapisource.notification.dto.NotificationSettingsRequest;
import com.syncly.synclyapisource.notification.dto.NotificationSettingsResponse;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface NotificationService {

    Mono<Void> sendToUser(UUID userId, NotificationPayload payload);

    Mono<Void> notifyLowStock(UUID userId, UUID productId, String productName, int available, int threshold);

    Flux<NotificationSettingsResponse> getAll(UUID userId);

    Mono<NotificationSettingsResponse> upsertSettings(UUID userId, String channel, NotificationSettingsRequest request);

    Mono<NotificationSettingsResponse> getSettings(UUID userId, String channel);

    Mono<Void> deleteSettings(UUID userId, String channel);

    Mono<Void> sendTestNotification(UUID userId, String channel);
}
