package com.syncly.synclyapisource.notification.controller;

import com.syncly.synclyapisource.notification.service.WebhookService;
import com.syncly.synclyapisource.platform.Platform;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/v1/webhooks")
@RequiredArgsConstructor
@Slf4j
public class WebhookController {

    private final WebhookService webhookService;

    @PostMapping("/shopee")
    public Mono<String> shopeeWebhook(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody String rawBody,
            ServerHttpResponse response) {

        String signature = extractShopeeSignature(authorization);
        return webhookService.handleWebhook(Platform.SHOPEE, rawBody, signature)
                .thenReturn("OK")
                .onErrorResume(e -> {
                    if (e instanceof com.syncly.synclyapisource.common.exception.AppException) {
                        log.warn("Shopee webhook signature invalid: {}", e.getMessage());
                        response.setStatusCode(HttpStatus.UNAUTHORIZED);
                        return Mono.just("INVALID_SIGNATURE");
                    }
                    log.error("Shopee webhook processing error: {}", e.getMessage(), e);
                    return Mono.just("OK");
                });
    }

    @PostMapping("/tiktok")
    public Mono<String> tiktokWebhook(
            @RequestHeader(value = "X-Tiktok-Signature", required = false) String signature,
            @RequestBody String rawBody,
            ServerHttpResponse response) {

        String sig = signature != null ? signature : "";
        return webhookService.handleWebhook(Platform.TIKTOK, rawBody, sig)
                .thenReturn("OK")
                .onErrorResume(e -> {
                    if (e instanceof com.syncly.synclyapisource.common.exception.AppException) {
                        log.warn("TikTok webhook signature invalid: {}", e.getMessage());
                        response.setStatusCode(HttpStatus.UNAUTHORIZED);
                        return Mono.just("INVALID_SIGNATURE");
                    }
                    log.error("TikTok webhook processing error: {}", e.getMessage(), e);
                    return Mono.just("OK");
                });
    }

    private String extractShopeeSignature(String authorization) {
        if (authorization == null) return "";
        return authorization.startsWith("sha256=") ? authorization.substring(7) : authorization;
    }
}
