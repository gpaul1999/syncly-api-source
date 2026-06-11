package com.syncly.synclyapisource.notification.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.notification.config.RabbitMQConfig;
import com.syncly.synclyapisource.notification.dto.OrderSyncMessage;
import com.syncly.synclyapisource.notification.entity.WebhookEvent;
import com.syncly.synclyapisource.notification.repository.WebhookEventRepository;
import com.syncly.synclyapisource.notification.service.WebhookService;
import com.syncly.synclyapisource.platform.Platform;
import com.syncly.synclyapisource.platform.PlatformAdapter;
import com.syncly.synclyapisource.shop.config.ShopeeProperties;
import com.syncly.synclyapisource.shop.config.TiktokProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
public class WebhookServiceImpl implements WebhookService {

    private final WebhookEventRepository webhookEventRepository;
    private final RabbitTemplate rabbitTemplate;
    private final ObjectMapper objectMapper;
    private final Map<Platform, PlatformAdapter> adapters;
    private final ShopeeProperties shopeeProperties;
    private final TiktokProperties tiktokProperties;

    public WebhookServiceImpl(
            WebhookEventRepository webhookEventRepository,
            RabbitTemplate rabbitTemplate,
            ObjectMapper objectMapper,
            List<PlatformAdapter> adapterList,
            ShopeeProperties shopeeProperties,
            TiktokProperties tiktokProperties) {
        this.webhookEventRepository = webhookEventRepository;
        this.rabbitTemplate = rabbitTemplate;
        this.objectMapper = objectMapper;
        this.adapters = adapterList.stream()
                .collect(Collectors.toMap(PlatformAdapter::getPlatform, Function.identity()));
        this.shopeeProperties = shopeeProperties;
        this.tiktokProperties = tiktokProperties;
    }

    @Override
    public Mono<Void> handleWebhook(Platform platform, String rawBody, String signature) {
        return Mono.fromCallable(() -> {
                    verifySignature(platform, rawBody, signature);
                    return parsePayload(platform, rawBody);
                })
                .subscribeOn(Schedulers.boundedElastic())
                .flatMap(parsed -> saveAndEnqueue(platform, rawBody, parsed));
    }

    // ── Signature verification ────────────────────────────────────────────────

    private void verifySignature(Platform platform, String body, String signature) {
        String secret = switch (platform) {
            case SHOPEE -> shopeeProperties.getPartnerKey();
            case TIKTOK -> tiktokProperties.getAppSecret();
        };

        PlatformAdapter adapter = adapters.get(platform);
        if (adapter == null || !adapter.verifyWebhookSignature(body, signature, secret)) {
            throw new AppException(ErrorCode.UNAUTHORIZED, "Invalid webhook signature");
        }
    }

    // ── Payload parsing ───────────────────────────────────────────────────────

    private WebhookPayload parsePayload(Platform platform, String body) {
        try {
            JsonNode root = objectMapper.readTree(body);
            return switch (platform) {
                case SHOPEE -> parseShopeePayload(root, body);
                case TIKTOK -> parseTiktokPayload(root, body);
            };
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            log.warn("Failed to parse webhook payload: {}", e.getMessage());
            // Return a fallback that will still be recorded
            return new WebhookPayload("UNKNOWN", "UNKNOWN", null, body);
        }
    }

    private WebhookPayload parseShopeePayload(JsonNode root, String body) {
        // Shopee webhook: { "code": 3, "shop_id": 123, "data": { "ordersn": "...", "status": "..." } }
        String shopId = root.path("shop_id").asText(null);
        JsonNode data = root.path("data");
        String orderSn = data.path("ordersn").asText(null);
        // Derive a unique event ID from shop + ordersn + code
        int code = root.path("code").asInt(0);
        String eventId = shopId + "_" + orderSn + "_" + code + "_"
                + root.path("timestamp").asLong(0);
        return new WebhookPayload("ORDER_STATUS_UPDATE", shopId, eventId, body);
    }

    private WebhookPayload parseTiktokPayload(JsonNode root, String body) {
        // TikTok webhook: { "type": "order", "event": "ORDER_CREATED", "shop_id": "...", "data": {...} }
        String shopId = root.path("shop_id").asText(null);
        String event = root.path("event").asText("UNKNOWN");
        // TikTok often includes a message_id
        String messageId = root.path("message_id").asText(null);
        if (messageId == null || messageId.isBlank()) {
            messageId = root.path("data").path("order_id").asText(null);
        }
        return new WebhookPayload(event, shopId, messageId, body);
    }

    // ── Persist + enqueue ─────────────────────────────────────────────────────

    private Mono<Void> saveAndEnqueue(Platform platform, String rawBody, WebhookPayload parsed) {
        if (parsed.eventId() == null) {
            // No event ID — record but skip queue to avoid duplicate ambiguity
            return saveWebhookEvent(platform, parsed, null).then();
        }

        return webhookEventRepository.findByPlatformAndEventId(platform.name(), parsed.eventId())
                .hasElement()
                .flatMap(isDuplicate -> {
                    if (isDuplicate) {
                        log.debug("Duplicate webhook event {}/{}, skipping", platform, parsed.eventId());
                        return Mono.<Void>empty();
                    }
                    return saveWebhookEvent(platform, parsed, null)
                            .flatMap(savedEvent -> Mono.fromRunnable(() ->
                                    enqueueOrderSync(platform, parsed, savedEvent.getId())
                            ).subscribeOn(Schedulers.boundedElastic()))
                            .then();
                });
    }

    private Mono<WebhookEvent> saveWebhookEvent(Platform platform, WebhookPayload parsed, UUID id) {
        WebhookEvent event = WebhookEvent.builder()
                .id(id != null ? id : UUID.randomUUID())
                .platform(platform.name())
                .eventType(parsed.eventType())
                .eventId(parsed.eventId())
                .shopId(parsed.shopId())
                .payload(parsed.rawBody())
                .status("PENDING")
                .retryCount(0)
                .createdAt(OffsetDateTime.now())
                .build();
        return webhookEventRepository.save(event);
    }

    private void enqueueOrderSync(Platform platform, WebhookPayload parsed, UUID webhookEventId) {
        try {
            JsonNode root = objectMapper.readTree(parsed.rawBody());
            String platformOrderId = extractOrderId(platform, root);

            if (platformOrderId == null) {
                log.warn("Cannot extract order ID from {} webhook, skipping enqueue", platform);
                return;
            }

            OrderSyncMessage message = OrderSyncMessage.builder()
                    .shopId(null)                       // resolved by consumer
                    .platform(platform.name())
                    .platformShopId(parsed.shopId())    // platform-native shop ID
                    .platformOrderId(platformOrderId)
                    .eventType(parsed.eventType())
                    .webhookEventId(webhookEventId)
                    .build();

            rabbitTemplate.convertAndSend(
                    RabbitMQConfig.ORDER_SYNC_EXCHANGE,
                    RabbitMQConfig.ROUTING_KEY,
                    message);
        } catch (Exception e) {
            log.error("Failed to enqueue order sync message: {}", e.getMessage(), e);
        }
    }

    private String extractOrderId(Platform platform, JsonNode root) {
        return switch (platform) {
            case SHOPEE -> root.path("data").path("ordersn").asText(null);
            case TIKTOK -> root.path("data").path("order_id").asText(null);
        };
    }

    private record WebhookPayload(String eventType, String shopId, String eventId, String rawBody) {}
}
