package com.syncly.synclyapisource.notification.repository;

import com.syncly.synclyapisource.notification.entity.WebhookEvent;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface WebhookEventRepository extends R2dbcRepository<WebhookEvent, UUID> {

    Mono<WebhookEvent> findByPlatformAndEventId(String platform, String eventId);

    Flux<WebhookEvent> findByStatusAndRetryCountLessThan(String status, int maxRetries);
}
