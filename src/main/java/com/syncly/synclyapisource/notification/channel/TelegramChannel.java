package com.syncly.synclyapisource.notification.channel;

import com.syncly.synclyapisource.notification.config.NotificationProperties;
import com.syncly.synclyapisource.notification.dto.NotificationPayload;
import com.syncly.synclyapisource.notification.enums.NotificationChannelType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.Map;

@Component
@Slf4j
public class TelegramChannel implements NotificationChannel {

    private final WebClient webClient;
    private final NotificationProperties properties;

    public TelegramChannel(NotificationProperties properties) {
        this.webClient = WebClient.builder().build();
        this.properties = properties;
    }

    @Override
    public NotificationChannelType getType() {
        return NotificationChannelType.TELEGRAM;
    }

    @Override
    public Mono<Void> send(String recipient, NotificationPayload payload) {
        NotificationProperties.Telegram cfg = properties.getTelegram();
        if (!cfg.isConfigured()) {
            log.debug("Telegram bot token not configured — skipping notification");
            return Mono.empty();
        }

        String text = "<b>" + escapeHtml(payload.getTitle()) + "</b>\n" + escapeHtml(payload.getBody());
        String url = cfg.getApiUrl() + "/bot" + cfg.getBotToken() + "/sendMessage";

        return webClient.post()
                .uri(url)
                .bodyValue(Map.of(
                        "chat_id", recipient,
                        "text", text,
                        "parse_mode", "HTML"
                ))
                .retrieve()
                .bodyToMono(Map.class)
                .flatMap(resp -> {
                    Object ok = resp.get("ok");
                    if (Boolean.FALSE.equals(ok)) {
                        log.warn("Telegram API error for chat_id {}: {}", recipient, resp.get("description"));
                    }
                    return Mono.<Void>empty();
                })
                .doOnError(e -> log.warn("Telegram send failed to {}: {}", recipient, e.getMessage()))
                .onErrorResume(e -> Mono.empty());
    }

    private String escapeHtml(String text) {
        if (text == null) return "";
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
