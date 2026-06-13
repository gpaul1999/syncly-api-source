package com.syncly.synclyapisource.shipment.controller;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.syncly.synclyapisource.common.util.SignatureUtil;
import com.syncly.synclyapisource.shipment.config.ShipmentProperties;
import com.syncly.synclyapisource.shipment.dto.GhnWebhookPayload;
import com.syncly.synclyapisource.shipment.dto.GhtkWebhookPayload;
import com.syncly.synclyapisource.shipment.enums.ShipmentCarrier;
import com.syncly.synclyapisource.shipment.service.ShipmentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

@RestController
@RequestMapping("/api/v1/webhooks/shipment")
@RequiredArgsConstructor
@Slf4j
public class ShipmentWebhookController {

    private final ShipmentService shipmentService;
    private final ShipmentProperties shipmentProperties;
    private final ObjectMapper objectMapper;

    @PostMapping("/ghn")
    public Mono<String> ghnWebhook(
            @RequestHeader(value = "X-GHN-Signature", required = false) String signature,
            @RequestBody String rawBody,
            ServerHttpResponse response) {

        ShipmentProperties.Ghn cfg = shipmentProperties.getGhn();
        if (cfg.getWebhookSecret() != null && !cfg.getWebhookSecret().isBlank()) {
            if (signature == null || !SignatureUtil.verify(cfg.getWebhookSecret(), rawBody, signature)) {
                log.warn("GHN webhook signature invalid");
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return Mono.just("INVALID_SIGNATURE");
            }
        }

        GhnWebhookPayload payload;
        try {
            payload = objectMapper.readValue(rawBody, GhnWebhookPayload.class);
        } catch (Exception e) {
            log.warn("Failed to parse GHN webhook body: {}", e.getMessage());
            response.setStatusCode(HttpStatus.BAD_REQUEST);
            return Mono.just("INVALID_PAYLOAD");
        }

        if (payload.getOrderCode() == null || payload.getStatus() == null) {
            response.setStatusCode(HttpStatus.BAD_REQUEST);
            return Mono.just("MISSING_FIELDS");
        }

        log.debug("GHN webhook: tracking={}, status={}", payload.getOrderCode(), payload.getStatus());

        String description = payload.getExplanatoryStatus() != null
                ? payload.getExplanatoryStatus() : "GHN webhook";

        return shipmentService
                .applyCarrierStatus(ShipmentCarrier.GHN.name(), payload.getOrderCode(),
                        payload.getStatus(), description)
                .thenReturn("OK")
                .onErrorResume(e -> {
                    log.error("GHN webhook processing error: {}", e.getMessage(), e);
                    return Mono.just("OK");
                });
    }

    @PostMapping("/ghtk")
    public Mono<String> ghtkWebhook(
            @RequestHeader(value = "X-GHTK-Signature", required = false) String signature,
            @RequestBody String rawBody,
            ServerHttpResponse response) {

        ShipmentProperties.Ghtk cfg = shipmentProperties.getGhtk();
        if (cfg.getWebhookSecret() != null && !cfg.getWebhookSecret().isBlank()) {
            if (signature == null || !SignatureUtil.verify(cfg.getWebhookSecret(), rawBody, signature)) {
                log.warn("GHTK webhook signature invalid");
                response.setStatusCode(HttpStatus.UNAUTHORIZED);
                return Mono.just("INVALID_SIGNATURE");
            }
        }

        GhtkWebhookPayload payload;
        try {
            payload = objectMapper.readValue(rawBody, GhtkWebhookPayload.class);
        } catch (Exception e) {
            log.warn("Failed to parse GHTK webhook body: {}", e.getMessage());
            response.setStatusCode(HttpStatus.BAD_REQUEST);
            return Mono.just("INVALID_PAYLOAD");
        }

        if (payload.getLabelId() == null || payload.getStatusId() == null) {
            response.setStatusCode(HttpStatus.BAD_REQUEST);
            return Mono.just("MISSING_FIELDS");
        }

        log.debug("GHTK webhook: tracking={}, status={}", payload.getLabelId(), payload.getStatusId());

        String description = payload.getReason() != null ? payload.getReason() : "GHTK webhook";

        return shipmentService
                .applyCarrierStatus(ShipmentCarrier.GHTK.name(), payload.getLabelId(),
                        payload.getStatusId(), description)
                .thenReturn("OK")
                .onErrorResume(e -> {
                    log.error("GHTK webhook processing error: {}", e.getMessage(), e);
                    return Mono.just("OK");
                });
    }
}
