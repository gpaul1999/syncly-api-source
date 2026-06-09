package com.syncly.synclyapisource.notification.repository;

import com.syncly.synclyapisource.notification.entity.NotificationSettings;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface NotificationSettingsRepository extends ReactiveCrudRepository<NotificationSettings, UUID> {

    Flux<NotificationSettings> findByUserId(UUID userId);

    Flux<NotificationSettings> findByUserIdAndEnabled(UUID userId, boolean enabled);

    Mono<NotificationSettings> findByUserIdAndChannel(UUID userId, String channel);
}
