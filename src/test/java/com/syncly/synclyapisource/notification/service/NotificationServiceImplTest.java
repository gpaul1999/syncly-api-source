package com.syncly.synclyapisource.notification.service;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.notification.channel.NotificationChannel;
import com.syncly.synclyapisource.notification.dto.NotificationPayload;
import com.syncly.synclyapisource.notification.dto.NotificationSettingsRequest;
import com.syncly.synclyapisource.notification.entity.NotificationSettings;
import com.syncly.synclyapisource.notification.enums.NotificationChannelType;
import com.syncly.synclyapisource.notification.enums.NotificationEvent;
import com.syncly.synclyapisource.notification.repository.NotificationSettingsRepository;
import com.syncly.synclyapisource.notification.service.impl.NotificationServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationServiceImplTest {

    @Mock private NotificationSettingsRepository settingsRepository;
    @Mock private NotificationChannel            telegramChannel;
    @Mock private NotificationChannel            zaloChannel;

    private NotificationServiceImpl service;

    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        when(telegramChannel.getType()).thenReturn(NotificationChannelType.TELEGRAM);
        when(zaloChannel.getType()).thenReturn(NotificationChannelType.ZALO);
        service = new NotificationServiceImpl(settingsRepository, List.of(telegramChannel, zaloChannel));
    }

    // ── sendToUser ────────────────────────────────────────────────────────────

    @Test
    void sendToUser_sendsToAllEnabledChannels() {
        NotificationSettings tgSettings = settings(userId, "TELEGRAM", "123456", true);
        NotificationSettings zaloSettings = settings(userId, "ZALO", "zalo-id", true);
        NotificationPayload payload = testPayload();

        when(settingsRepository.findByUserIdAndEnabled(userId, true))
                .thenReturn(Flux.just(tgSettings, zaloSettings));
        when(telegramChannel.send("123456", payload)).thenReturn(Mono.empty());
        when(zaloChannel.send("zalo-id", payload)).thenReturn(Mono.empty());

        StepVerifier.create(service.sendToUser(userId, payload))
                .verifyComplete();

        verify(telegramChannel).send("123456", payload);
        verify(zaloChannel).send("zalo-id", payload);
    }

    @Test
    void sendToUser_withNoEnabledSettings_completesWithoutSending() {
        when(settingsRepository.findByUserIdAndEnabled(userId, true))
                .thenReturn(Flux.empty());

        StepVerifier.create(service.sendToUser(userId, testPayload()))
                .verifyComplete();

        verify(telegramChannel, never()).send(any(), any());
        verify(zaloChannel, never()).send(any(), any());
    }

    @Test
    void sendToUser_channelThrowsError_swallowsAndContinues() {
        NotificationSettings tgSettings = settings(userId, "TELEGRAM", "123456", true);
        NotificationSettings zaloSettings = settings(userId, "ZALO", "zalo-id", true);
        NotificationPayload payload = testPayload();

        when(settingsRepository.findByUserIdAndEnabled(userId, true))
                .thenReturn(Flux.just(tgSettings, zaloSettings));
        when(telegramChannel.send("123456", payload))
                .thenReturn(Mono.error(new RuntimeException("Telegram down")));
        when(zaloChannel.send("zalo-id", payload)).thenReturn(Mono.empty());

        StepVerifier.create(service.sendToUser(userId, payload))
                .verifyComplete();

        verify(zaloChannel).send("zalo-id", payload);
    }

    @Test
    void sendToUser_unknownChannelTypeInDb_isSkipped() {
        NotificationSettings unknown = settings(userId, "UNKNOWN_CHANNEL", "recipient", true);
        when(settingsRepository.findByUserIdAndEnabled(userId, true))
                .thenReturn(Flux.just(unknown));

        StepVerifier.create(service.sendToUser(userId, testPayload()))
                .verifyComplete();

        verify(telegramChannel, never()).send(any(), any());
        verify(zaloChannel, never()).send(any(), any());
    }

    // ── notifyLowStock ────────────────────────────────────────────────────────

    @Test
    void notifyLowStock_buildsCorrectPayloadAndSends() {
        UUID productId = UUID.randomUUID();
        NotificationSettings tgSettings = settings(userId, "TELEGRAM", "chat-id", true);

        when(settingsRepository.findByUserIdAndEnabled(userId, true))
                .thenReturn(Flux.just(tgSettings));
        when(telegramChannel.send(eq("chat-id"), any(NotificationPayload.class)))
                .thenReturn(Mono.empty());

        StepVerifier.create(service.notifyLowStock(userId, productId, "T-Shirt", 2, 5))
                .verifyComplete();

        verify(telegramChannel).send(eq("chat-id"), argThat(p ->
                p.getEvent() == NotificationEvent.LOW_STOCK &&
                p.getBody().contains("T-Shirt") &&
                p.getBody().contains("2")));
    }

    // ── upsertSettings ────────────────────────────────────────────────────────

    @Test
    void upsertSettings_existingChannel_updatesRecipient() {
        NotificationSettings existing = settings(userId, "TELEGRAM", "old-id", false);
        NotificationSettingsRequest req = settingsRequest("new-id", true);

        when(settingsRepository.findByUserIdAndChannel(userId, "TELEGRAM"))
                .thenReturn(Mono.just(existing));
        when(settingsRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));

        StepVerifier.create(service.upsertSettings(userId, "TELEGRAM", req))
                .assertNext(r -> {
                    assertThat(r.getRecipient()).isEqualTo("new-id");
                    assertThat(r.isEnabled()).isTrue();
                })
                .verifyComplete();
    }

    @Test
    void upsertSettings_newChannel_createsSettings() {
        NotificationSettingsRequest req = settingsRequest("chat-123", true);

        when(settingsRepository.findByUserIdAndChannel(userId, "TELEGRAM"))
                .thenReturn(Mono.empty());
        when(settingsRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));

        StepVerifier.create(service.upsertSettings(userId, "TELEGRAM", req))
                .assertNext(r -> {
                    assertThat(r.getChannel()).isEqualTo("TELEGRAM");
                    assertThat(r.getRecipient()).isEqualTo("chat-123");
                })
                .verifyComplete();
    }

    @Test
    void upsertSettings_invalidChannel_throwsNotificationChannelInvalid() {
        // validateChannel() throws synchronously before a Mono is created
        assertThatThrownBy(() -> service.upsertSettings(userId, "INVALID_CH", settingsRequest("x", true)))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.NOTIFICATION_CHANNEL_INVALID);
    }

    // ── deleteSettings ────────────────────────────────────────────────────────

    @Test
    void deleteSettings_existingSettings_deletesSuccessfully() {
        NotificationSettings existing = settings(userId, "TELEGRAM", "chat-id", true);

        when(settingsRepository.findByUserIdAndChannel(userId, "TELEGRAM"))
                .thenReturn(Mono.just(existing));
        when(settingsRepository.delete(existing)).thenReturn(Mono.empty());

        StepVerifier.create(service.deleteSettings(userId, "TELEGRAM"))
                .verifyComplete();

        verify(settingsRepository).delete(existing);
    }

    @Test
    void deleteSettings_notFound_throwsNotificationSettingsNotFound() {
        when(settingsRepository.findByUserIdAndChannel(userId, "TELEGRAM"))
                .thenReturn(Mono.empty());

        StepVerifier.create(service.deleteSettings(userId, "TELEGRAM"))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.NOTIFICATION_SETTINGS_NOT_FOUND)
                .verify();
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private NotificationSettings settings(UUID uid, String channel, String recipient, boolean enabled) {
        return NotificationSettings.builder()
                .id(UUID.randomUUID())
                .userId(uid)
                .channel(channel)
                .recipient(recipient)
                .enabled(enabled)
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();
    }

    private NotificationSettingsRequest settingsRequest(String recipient, boolean enabled) {
        NotificationSettingsRequest req = new NotificationSettingsRequest();
        req.setRecipient(recipient);
        req.setEnabled(enabled);
        return req;
    }

    private NotificationPayload testPayload() {
        return NotificationPayload.builder()
                .event(NotificationEvent.ORDER_CREATED)
                .title("Test Title")
                .body("Test Body")
                .build();
    }
}
