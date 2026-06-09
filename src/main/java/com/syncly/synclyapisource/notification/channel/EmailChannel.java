package com.syncly.synclyapisource.notification.channel;

import com.syncly.synclyapisource.notification.dto.NotificationPayload;
import com.syncly.synclyapisource.notification.enums.NotificationChannelType;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
@Slf4j
public class EmailChannel implements NotificationChannel {

    @Override
    public NotificationChannelType getType() {
        return NotificationChannelType.EMAIL;
    }

    @Override
    public Mono<Void> send(String recipient, NotificationPayload payload) {
        // TODO: wire up Spring Mail / SendGrid when SMTP config is available
        log.info("[EMAIL → {}] {}: {}", recipient, payload.getTitle(), payload.getBody());
        return Mono.empty();
    }
}
