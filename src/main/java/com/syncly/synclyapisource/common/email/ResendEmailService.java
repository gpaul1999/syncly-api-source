package com.syncly.synclyapisource.common.email;

import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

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
    public Mono<Void> sendPasswordResetEmail(String toEmail, String resetLink) {
        if (properties.getApiKey() == null || properties.getApiKey().isBlank()) {
            log.warn("[EMAIL] Resend API key not configured — skipping send to {}", toEmail);
            log.info("[EMAIL] Reset link (dev): {}", resetLink);
            return Mono.empty();
        }

        String html = buildResetEmailHtml(resetLink);

        Map<String, Object> body = Map.of(
                "from", properties.getFrom(),
                "to", List.of(toEmail),
                "subject", "Đặt lại mật khẩu Syncly",
                "html", html
        );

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

    private String buildResetEmailHtml(String resetLink) {
        return """
                <!DOCTYPE html>
                <html>
                <body style="font-family:Arial,sans-serif;background:#f4f4f4;padding:40px 0">
                  <div style="max-width:480px;margin:0 auto;background:#fff;border-radius:8px;padding:40px">
                    <h2 style="color:#1a1a1a;margin-bottom:8px">Đặt lại mật khẩu</h2>
                    <p style="color:#555;margin-bottom:24px">
                      Bạn vừa yêu cầu đặt lại mật khẩu cho tài khoản Syncly.<br>
                      Nhấn vào nút bên dưới để tiếp tục. Liên kết có hiệu lực trong <strong>15 phút</strong>.
                    </p>
                    <a href="%s"
                       style="display:inline-block;background:#2563eb;color:#fff;padding:12px 28px;
                              border-radius:6px;text-decoration:none;font-weight:600">
                      Đặt lại mật khẩu
                    </a>
                    <p style="color:#999;font-size:13px;margin-top:32px">
                      Nếu bạn không yêu cầu điều này, hãy bỏ qua email này.<br>
                      Mật khẩu của bạn sẽ không thay đổi.
                    </p>
                  </div>
                </body>
                </html>
                """.formatted(resetLink);
    }
}
