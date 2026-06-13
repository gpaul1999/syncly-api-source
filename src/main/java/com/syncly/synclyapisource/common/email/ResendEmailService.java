package com.syncly.synclyapisource.common.email;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@Slf4j
public class ResendEmailService implements EmailService {

    private static final String RESEND_API_URL = "https://api.resend.com/emails";

    private final WebClient webClient;
    private final ResendProperties properties;

    public ResendEmailService(ResendProperties properties) {
        this.properties = properties;
        this.webClient = WebClient.builder()
                .baseUrl(RESEND_API_URL)
                .defaultHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                .build();
    }

    @Override
    public Mono<Void> sendPasswordResetEmail(String toEmail, String name, String resetLink) {
        if (properties.getApiKey() == null || properties.getApiKey().isBlank()) {
            log.warn("[EMAIL] Resend API key not configured — skipping send to {}", toEmail);
            log.info("[EMAIL] Reset link (dev): {}", resetLink);
            return Mono.empty();
        }

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("from", properties.getFrom());
        body.put("to", List.of(toEmail));
        body.put("subject", "Đặt lại mật khẩu Syncly");
        body.put("template_alias", "password-reset");
        body.put("variables", Map.of("name", name, "reset_link", resetLink));

        return webClient.post()
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getApiKey())
                .bodyValue(body)
                .retrieve()
                .toBodilessEntity()
                .doOnSuccess(r -> log.info("[EMAIL] Password reset email sent to {}", toEmail))
                .doOnError(e -> log.error("[EMAIL] Failed to send password reset email to {}: {}", toEmail, e.getMessage()))
                .onErrorResume(e -> Mono.empty())
                .then();
    }
}
