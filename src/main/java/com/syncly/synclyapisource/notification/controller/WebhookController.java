package com.syncly.synclyapisource.notification.controller;

import com.syncly.synclyapisource.notification.service.WebhookService;
import com.syncly.synclyapisource.platform.Platform;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/v1/webhooks")
@RequiredArgsConstructor
@Slf4j
public class WebhookController {

    private final WebhookService webhookService;

    /**
     * Shopee webhook. Signature is in Authorization header as "sha256={hex}".
     * Always returns 200 to Shopee after validation; non-200 would trigger retries.
     */
    @PostMapping("/shopee")
    public Mono<ResponseEntity<String>> shopeeWebhook(
            @RequestHeader(value = "Authorization", required = false) String authorization,
            @RequestBody String rawBody) {

        String signature = extractShopeeSignature(authorization);
        return webhookService.handleWebhook(Platform.SHOPEE, rawBody, signature)
                .thenReturn(ResponseEntity.ok("OK"))
                .onErrorResume(e -> {
                    if (e instanceof com.syncly.synclyapisource.common.exception.AppException) {
                        log.warn("Shopee webhook signature invalid: {}", e.getMessage());
                        return Mono.just(ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("INVALID_SIGNATURE"));
                    }
                    log.error("Shopee webhook processing error: {}", e.getMessage(), e);
                    return Mono.just(ResponseEntity.ok("OK")); // ack to prevent platform retries
                });
    }

    /**
     * TikTok webhook. Signature is in X-Tiktok-Signature header.
     */
    @PostMapping("/tiktok")
    public Mono<ResponseEntity<String>> tiktokWebhook(
            @RequestHeader(value = "X-Tiktok-Signature", required = false) String signature,
            @RequestBody String rawBody) {

        String sig = signature != null ? signature : "";
        return webhookService.handleWebhook(Platform.TIKTOK, rawBody, sig)
                .thenReturn(ResponseEntity.ok("OK"))
                .onErrorResume(e -> {
                    if (e instanceof com.syncly.synclyapisource.common.exception.AppException) {
                        log.warn("TikTok webhook signature invalid: {}", e.getMessage());
                        return Mono.just(ResponseEntity.status(HttpStatus.UNAUTHORIZED).body("INVALID_SIGNATURE"));
                    }
                    log.error("TikTok webhook processing error: {}", e.getMessage(), e);
                    return Mono.just(ResponseEntity.ok("OK"));
                });
    }

    private String extractShopeeSignature(String authorization) {
        if (authorization == null) return "";
        return authorization.startsWith("sha256=") ? authorization.substring(7) : authorization;
    }
}
