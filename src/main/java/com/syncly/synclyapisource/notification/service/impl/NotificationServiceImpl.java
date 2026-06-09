package com.syncly.synclyapisource.notification.service.impl;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.notification.channel.NotificationChannel;
import com.syncly.synclyapisource.notification.dto.NotificationPayload;
import com.syncly.synclyapisource.notification.dto.NotificationSettingsRequest;
import com.syncly.synclyapisource.notification.dto.NotificationSettingsResponse;
import com.syncly.synclyapisource.notification.entity.NotificationSettings;
import com.syncly.synclyapisource.notification.enums.NotificationChannelType;
import com.syncly.synclyapisource.notification.enums.NotificationEvent;
import com.syncly.synclyapisource.notification.repository.NotificationSettingsRepository;
import com.syncly.synclyapisource.notification.service.NotificationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
public class NotificationServiceImpl implements NotificationService {

    private final NotificationSettingsRepository settingsRepository;
    private final Map<NotificationChannelType, NotificationChannel> channels;

    public NotificationServiceImpl(
            NotificationSettingsRepository settingsRepository,
            List<NotificationChannel> channelList) {
        this.settingsRepository = settingsRepository;
        this.channels = channelList.stream()
                .collect(Collectors.toMap(NotificationChannel::getType, Function.identity()));
    }

    @Override
    public Mono<Void> sendToUser(UUID userId, NotificationPayload payload) {
        return settingsRepository.findByUserIdAndEnabled(userId, true)
                .flatMap(settings -> {
                    NotificationChannelType type;
                    try {
                        type = NotificationChannelType.valueOf(settings.getChannel());
                    } catch (IllegalArgumentException e) {
                        return Mono.empty();
                    }
                    NotificationChannel channel = channels.get(type);
                    if (channel == null) return Mono.empty();
                    return channel.send(settings.getRecipient(), payload)
                            .onErrorResume(e -> {
                                log.warn("Failed to send {} to {}: {}",
                                        settings.getChannel(), settings.getRecipient(), e.getMessage());
                                return Mono.empty();
                            });
                })
                .then();
    }

    @Override
    public Mono<Void> notifyLowStock(UUID userId, UUID productId, String productName,
                                      int available, int threshold) {
        NotificationPayload payload = NotificationPayload.builder()
                .event(NotificationEvent.LOW_STOCK)
                .title("Cảnh báo tồn kho thấp")
                .body("Sản phẩm \"" + productName + "\" còn " + available
                        + " sản phẩm (ngưỡng: " + threshold + ")")
                .relatedId(productId)
                .build();
        return sendToUser(userId, payload);
    }

    @Override
    public Flux<NotificationSettingsResponse> getAll(UUID userId) {
        return settingsRepository.findByUserId(userId)
                .map(NotificationSettingsResponse::from);
    }

    @Override
    public Mono<NotificationSettingsResponse> upsertSettings(UUID userId, String channel,
                                                              NotificationSettingsRequest request) {
        validateChannel(channel);
        return settingsRepository.findByUserIdAndChannel(userId, channel)
                .flatMap(existing -> {
                    existing.setRecipient(request.getRecipient());
                    existing.setEnabled(request.isEnabled());
                    existing.setUpdatedAt(OffsetDateTime.now());
                    return settingsRepository.save(existing);
                })
                .switchIfEmpty(Mono.defer(() -> {
                    NotificationSettings settings = NotificationSettings.builder()
                            .id(UUID.randomUUID())
                            .userId(userId)
                            .channel(channel)
                            .recipient(request.getRecipient())
                            .enabled(request.isEnabled())
                            .createdAt(OffsetDateTime.now())
                            .updatedAt(OffsetDateTime.now())
                            .build();
                    return settingsRepository.save(settings);
                }))
                .map(NotificationSettingsResponse::from);
    }

    @Override
    public Mono<NotificationSettingsResponse> getSettings(UUID userId, String channel) {
        validateChannel(channel);
        return settingsRepository.findByUserIdAndChannel(userId, channel)
                .switchIfEmpty(Mono.error(new AppException(
                        ErrorCode.NOTIFICATION_SETTINGS_NOT_FOUND,
                        "No settings for channel: " + channel)))
                .map(NotificationSettingsResponse::from);
    }

    @Override
    public Mono<Void> deleteSettings(UUID userId, String channel) {
        validateChannel(channel);
        return settingsRepository.findByUserIdAndChannel(userId, channel)
                .switchIfEmpty(Mono.error(new AppException(
                        ErrorCode.NOTIFICATION_SETTINGS_NOT_FOUND,
                        "No settings for channel: " + channel)))
                .flatMap(settingsRepository::delete);
    }

    @Override
    public Mono<Void> sendTestNotification(UUID userId, String channel) {
        validateChannel(channel);
        return settingsRepository.findByUserIdAndChannel(userId, channel)
                .switchIfEmpty(Mono.error(new AppException(
                        ErrorCode.NOTIFICATION_SETTINGS_NOT_FOUND,
                        "No settings for channel: " + channel)))
                .flatMap(settings -> {
                    NotificationChannelType type = NotificationChannelType.valueOf(settings.getChannel());
                    NotificationChannel ch = channels.get(type);
                    if (ch == null) {
                        return Mono.error(new AppException(
                                ErrorCode.NOTIFICATION_CHANNEL_NOT_CONFIGURED,
                                "Channel implementation not available: " + channel));
                    }
                    NotificationPayload payload = NotificationPayload.builder()
                            .event(NotificationEvent.ORDER_CREATED)
                            .title("Syncly — Test notification")
                            .body("Kênh thông báo " + channel + " đã được cấu hình thành công!")
                            .build();
                    return ch.send(settings.getRecipient(), payload);
                });
    }

    private void validateChannel(String channel) {
        try {
            NotificationChannelType.valueOf(channel);
        } catch (IllegalArgumentException e) {
            throw new AppException(ErrorCode.NOTIFICATION_CHANNEL_INVALID,
                    "Unknown channel: " + channel + ". Valid values: TELEGRAM, ZALO, EMAIL");
        }
    }
}
