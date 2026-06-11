package com.syncly.synclyapisource.notification.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.notification.entity.WebhookEvent;
import com.syncly.synclyapisource.notification.repository.WebhookEventRepository;
import com.syncly.synclyapisource.notification.service.impl.WebhookServiceImpl;
import com.syncly.synclyapisource.platform.Platform;
import com.syncly.synclyapisource.platform.PlatformAdapter;
import com.syncly.synclyapisource.shop.config.ShopeeProperties;
import com.syncly.synclyapisource.shop.config.TiktokProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WebhookServiceImplTest {

    @Mock private WebhookEventRepository webhookEventRepository;
    @Mock private RabbitTemplate         rabbitTemplate;
    @Mock private PlatformAdapter        shopeeAdapter;

    private WebhookServiceImpl service;

    private static final String SHOPEE_SECRET = "test-partner-key";

    // A minimal valid Shopee webhook body
    private static final String SHOPEE_BODY = """
            {"code":3,"shop_id":"12345","timestamp":1705296000,
             "data":{"ordersn":"240115ABCD","status":"CONFIRMED"}}""";

    @BeforeEach
    void setUp() {
        when(shopeeAdapter.getPlatform()).thenReturn(Platform.SHOPEE);

        ShopeeProperties shopeeProps = new ShopeeProperties();
        shopeeProps.setPartnerKey(SHOPEE_SECRET);

        service = new WebhookServiceImpl(
                webhookEventRepository,
                rabbitTemplate,
                new ObjectMapper(),
                List.of(shopeeAdapter),
                shopeeProps,
                new TiktokProperties());
    }

    // ── signature verification ────────────────────────────────────────────────

    @Test
    void handleWebhook_withInvalidSignature_throwsUnauthorized() {
        when(shopeeAdapter.verifyWebhookSignature(anyString(), anyString(), eq(SHOPEE_SECRET)))
                .thenReturn(false);

        StepVerifier.create(service.handleWebhook(Platform.SHOPEE, SHOPEE_BODY, "bad-sig"))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.UNAUTHORIZED)
                .verify();

        verifyNoInteractions(webhookEventRepository, rabbitTemplate);
    }

    @Test
    void handleWebhook_withValidSignature_savesEvent() {
        when(shopeeAdapter.verifyWebhookSignature(anyString(), anyString(), eq(SHOPEE_SECRET)))
                .thenReturn(true);
        when(webhookEventRepository.findByPlatformAndEventId(anyString(), anyString()))
                .thenReturn(Mono.empty());
        when(webhookEventRepository.save(any(WebhookEvent.class)))
                .thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(service.handleWebhook(Platform.SHOPEE, SHOPEE_BODY, "valid-sig"))
                .verifyComplete();

        verify(webhookEventRepository).save(argThat(e ->
                "SHOPEE".equals(e.getPlatform()) && "PENDING".equals(e.getStatus())));
    }

    // ── deduplication ─────────────────────────────────────────────────────────

    @Test
    void handleWebhook_withDuplicateEventId_skipsEnqueueAndSave() {
        when(shopeeAdapter.verifyWebhookSignature(anyString(), anyString(), eq(SHOPEE_SECRET)))
                .thenReturn(true);

        WebhookEvent existing = WebhookEvent.builder()
                .id(UUID.randomUUID())
                .platform("SHOPEE")
                .eventId("12345_240115ABCD_3_1705296000")
                .status("PROCESSED")
                .createdAt(OffsetDateTime.now())
                .build();

        when(webhookEventRepository.findByPlatformAndEventId(anyString(), anyString()))
                .thenReturn(Mono.just(existing));

        StepVerifier.create(service.handleWebhook(Platform.SHOPEE, SHOPEE_BODY, "sig"))
                .verifyComplete();

        // Duplicate — must not save a new event or enqueue
        verify(webhookEventRepository, never()).save(any());
        verifyNoInteractions(rabbitTemplate);
    }

    // ── enqueue ───────────────────────────────────────────────────────────────

    @Test
    void handleWebhook_withNewEvent_enqueuesToRabbit() {
        when(shopeeAdapter.verifyWebhookSignature(anyString(), anyString(), eq(SHOPEE_SECRET)))
                .thenReturn(true);
        when(webhookEventRepository.findByPlatformAndEventId(anyString(), anyString()))
                .thenReturn(Mono.empty());

        WebhookEvent saved = WebhookEvent.builder()
                .id(UUID.randomUUID())
                .platform("SHOPEE")
                .status("PENDING")
                .createdAt(OffsetDateTime.now())
                .build();
        when(webhookEventRepository.save(any(WebhookEvent.class))).thenReturn(Mono.just(saved));

        StepVerifier.create(service.handleWebhook(Platform.SHOPEE, SHOPEE_BODY, "sig"))
                .verifyComplete();

        verify(rabbitTemplate).convertAndSend(anyString(), anyString(), any(Object.class));
    }
}
