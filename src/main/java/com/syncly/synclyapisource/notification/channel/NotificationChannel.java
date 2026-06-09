package com.syncly.synclyapisource.notification.channel;

import com.syncly.synclyapisource.notification.dto.NotificationPayload;
import com.syncly.synclyapisource.notification.enums.NotificationChannelType;
import reactor.core.publisher.Mono;

public interface NotificationChannel {

    NotificationChannelType getType();

    Mono<Void> send(String recipient, NotificationPayload payload);
}
