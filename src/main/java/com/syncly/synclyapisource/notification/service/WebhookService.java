package com.syncly.synclyapisource.notification.service;

import com.syncly.synclyapisource.platform.Platform;
import reactor.core.publisher.Mono;

public interface WebhookService {

    /**
     * Validates the webhook signature, persists the event for idempotency,
     * and publishes an OrderSyncMessage to RabbitMQ.
     *
     * @param platform  source platform
     * @param rawBody   raw request body string
     * @param signature platform-provided signature header value
     * @return Mono.empty() on success; error on invalid signature or duplicate event
     */
    Mono<Void> handleWebhook(Platform platform, String rawBody, String signature);
}
