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
public class ZaloChannel implements NotificationChannel {

    private final WebClient webClient;
    private final NotificationProperties properties;

    public ZaloChannel(NotificationProperties properties) {
        this.webClient = WebClient.builder().build();
        this.properties = properties;
    }

    @Override
    public NotificationChannelType getType() {
        return NotificationChannelType.ZALO;
    }

    @Override
    public Mono<Void> send(String recipient, NotificationPayload payload) {
        NotificationProperties.Zalo cfg = properties.getZalo();
        if (!cfg.isConfigured()) {
            log.debug("Zalo OA access token not configured — skipping notification");
            return Mono.empty();
        }

        String text = payload.getTitle() + "\n" + payload.getBody();
        String url = cfg.getApiUrl() + "/v2.0/oa/message/cs";

        Map<String, Object> body = Map.of(
                "recipient", Map.of("user_id", recipient),
                "message", Map.of("text", text)
        );

        return webClient.post()
                .uri(url)
                .header("access_token", cfg.getAccessToken())
                .bodyValue(body)
                .retrieve()
                .bodyToMono(Map.class)
                .flatMap(resp -> {
                    Object errorCode = resp.get("error");
                    if (errorCode != null && !Integer.valueOf(0).equals(errorCode)) {
                        log.warn("Zalo OA API error for user_id {}: {} - {}",
                                recipient, errorCode, resp.get("message"));
                    }
                    return Mono.<Void>empty();
                })
                .doOnError(e -> log.warn("Zalo send failed to {}: {}", recipient, e.getMessage()))
                .onErrorResume(e -> Mono.empty());
    }
}
