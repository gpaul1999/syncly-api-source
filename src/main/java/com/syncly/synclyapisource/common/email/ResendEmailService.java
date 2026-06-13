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
        body.put("html", buildResetEmailHtml(name, resetLink));

        return webClient.post()
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + properties.getApiKey())
                .bodyValue(body)
                .retrieve()
                .onStatus(status -> status.isError(), response ->
                        response.bodyToMono(String.class)
                                .flatMap(errBody -> {
                                    log.error("[EMAIL] Resend {} — body: {}", response.statusCode(), errBody);
                                    return Mono.error(new RuntimeException("Email delivery failed (" + response.statusCode() + ")"));
                                }))
                .toBodilessEntity()
                .doOnSuccess(r -> log.info("[EMAIL] Password reset email sent to {}", toEmail))
                .then();
    }

    private String buildResetEmailHtml(String name, String resetLink) {
        return """
                <!DOCTYPE html>
                <html>
                <head>
                  <meta charset="UTF-8"/>
                  <meta name="viewport" content="width=device-width, initial-scale=1.0"/>
                </head>
                <body style="margin:0;padding:0;background:#f4f4f5;font-family:sans-serif;">
                  <table width="100%%" cellpadding="0" cellspacing="0">
                    <tr><td align="center" style="padding:40px 16px;">
                      <table width="520" cellpadding="0" cellspacing="0" style="background:#ffffff;border-radius:12px;overflow:hidden;">
                        <tr><td style="background:#1a1a2e;padding:24px 32px;text-align:center;">
                          <span style="font-size:18px;font-weight:600;color:#ffffff;">Syncly</span>
                        </td></tr>
                        <tr><td style="padding:32px;">
                          <p style="margin:0 0 24px;font-size:14px;color:#555;">Xin chào, <strong>%s</strong></p>
                          <h2 style="margin:0 0 12px;font-size:20px;font-weight:600;color:#111;">Đặt lại mật khẩu của bạn</h2>
                          <p style="margin:0 0 24px;font-size:14px;color:#555;line-height:1.7;">
                            Chúng tôi nhận được yêu cầu đặt lại mật khẩu cho tài khoản liên kết với địa chỉ email này.
                          </p>
                          <div style="text-align:center;margin:24px 0;">
                            <a href="%s"
                               style="display:inline-block;background:#1a1a2e;color:#fff;padding:12px 32px;border-radius:8px;font-size:14px;font-weight:600;text-decoration:none;">
                              Đặt lại mật khẩu
                            </a>
                          </div>
                          <div style="background:#fef2f2;border-left:3px solid #e24b4a;border-radius:6px;padding:12px 16px;margin:24px 0;">
                            <p style="margin:0;font-size:13px;color:#555;line-height:1.6;">
                              <strong style="color:#111;">Lưu ý:</strong> Link hết hạn sau <strong>15 phút</strong>.
                              Nếu bạn không yêu cầu, hãy bỏ qua email này.
                            </p>
                          </div>
                          <p style="margin:24px 0 0;font-size:13px;color:#888;line-height:1.6;">
                            Nếu nút không hoạt động, copy link này:<br/>
                            <a href="%s" style="color:#185fa5;font-size:12px;word-break:break-all;">%s</a>
                          </p>
                        </td></tr>
                        <tr><td style="border-top:1px solid #eee;padding:16px 32px;text-align:center;">
                          <p style="margin:0;font-size:12px;color:#aaa;">© 2026 Syncly · Chính sách bảo mật</p>
                        </td></tr>
                      </table>
                    </td></tr>
                  </table>
                </body>
                </html>
                """.formatted(name, resetLink, resetLink, resetLink);
    }
}
