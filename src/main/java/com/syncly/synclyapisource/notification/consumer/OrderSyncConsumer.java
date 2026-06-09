package com.syncly.synclyapisource.notification.consumer;

import com.syncly.synclyapisource.notification.config.RabbitMQConfig;
import com.syncly.synclyapisource.notification.dto.OrderSyncMessage;
import com.syncly.synclyapisource.notification.repository.WebhookEventRepository;
import com.syncly.synclyapisource.order.service.OrderSyncService;
import com.syncly.synclyapisource.platform.Platform;
import com.syncly.synclyapisource.shop.repository.ShopRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Consumes OrderSyncMessages from RabbitMQ and drives the reactive sync pipeline.
 * Spring AMQP runs this in its own thread pool — .block() is safe here.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class OrderSyncConsumer {

    private final OrderSyncService orderSyncService;
    private final ShopRepository shopRepository;
    private final WebhookEventRepository webhookEventRepository;

    @RabbitListener(queues = RabbitMQConfig.ORDER_SYNC_QUEUE)
    public void consume(OrderSyncMessage message) {
        log.debug("Processing order sync: platform={} orderId={}",
                message.getPlatform(), message.getPlatformOrderId());
        try {
            UUID shopId = resolveShopId(message);
            if (shopId == null) {
                log.warn("Could not resolve shop UUID for message: {}", message);
                markWebhookFailed(message.getWebhookEventId());
                return;
            }

            orderSyncService.syncOrder(shopId, message.getPlatformOrderId()).block();
            markWebhookProcessed(message.getWebhookEventId());

        } catch (Exception e) {
            log.error("Order sync failed for message {}: {}", message, e.getMessage(), e);
            markWebhookFailed(message.getWebhookEventId());
            throw new RuntimeException("Order sync failed", e);
        }
    }

    private UUID resolveShopId(OrderSyncMessage message) {
        if (message.getShopId() != null) return message.getShopId();
        if (message.getPlatformShopId() == null || message.getPlatform() == null) return null;

        try {
            Platform platform = Platform.valueOf(message.getPlatform());
            String platformShopId = message.getPlatformShopId();

            return shopRepository.findAll()
                    .filter(shop -> platform.name().equals(shop.getPlatform())
                            && platformShopId.equals(shop.getPlatformShopId())
                            && shop.getDeletedAt() == null)
                    .next()
                    .map(shop -> shop.getId())
                    .block();
        } catch (Exception e) {
            log.warn("Failed to resolve shop for platform={} shopId={}: {}",
                    message.getPlatform(), message.getPlatformShopId(), e.getMessage());
            return null;
        }
    }

    private void markWebhookProcessed(UUID webhookEventId) {
        if (webhookEventId == null) return;
        webhookEventRepository.findById(webhookEventId)
                .flatMap(event -> {
                    event.setStatus("PROCESSED");
                    event.setProcessedAt(OffsetDateTime.now());
                    return webhookEventRepository.save(event);
                })
                .subscribe();
    }

    private void markWebhookFailed(UUID webhookEventId) {
        if (webhookEventId == null) return;
        webhookEventRepository.findById(webhookEventId)
                .flatMap(event -> {
                    event.setStatus("FAILED");
                    event.setRetryCount(event.getRetryCount() + 1);
                    return webhookEventRepository.save(event);
                })
                .subscribe();
    }
}
