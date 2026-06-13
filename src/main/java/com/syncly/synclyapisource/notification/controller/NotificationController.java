package com.syncly.synclyapisource.notification.controller;

import com.syncly.synclyapisource.common.response.ApiResponse;
import com.syncly.synclyapisource.notification.dto.NotificationSettingsRequest;
import com.syncly.synclyapisource.notification.dto.NotificationSettingsResponse;
import com.syncly.synclyapisource.notification.service.NotificationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/notifications/settings")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    public Mono<ApiResponse<List<NotificationSettingsResponse>>> list(Authentication auth) {
        return notificationService.getAll(userId(auth))
                .collectList()
                .map(ApiResponse::success);
    }

    @GetMapping("/{channel}")
    public Mono<ApiResponse<NotificationSettingsResponse>> get(
            @PathVariable String channel, Authentication auth) {
        return notificationService.getSettings(userId(auth), channel.toUpperCase())
                .map(ApiResponse::success);
    }

    @PutMapping("/{channel}")
    public Mono<ApiResponse<NotificationSettingsResponse>> upsert(
            @PathVariable String channel,
            @Valid @RequestBody NotificationSettingsRequest request,
            Authentication auth) {
        return notificationService.upsertSettings(userId(auth), channel.toUpperCase(), request)
                .map(ApiResponse::success);
    }

    @DeleteMapping("/{channel}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> delete(@PathVariable String channel, Authentication auth) {
        return notificationService.deleteSettings(userId(auth), channel.toUpperCase());
    }

    @PostMapping("/{channel}/test")
    public Mono<ApiResponse<String>> test(@PathVariable String channel, Authentication auth) {
        return notificationService.sendTestNotification(userId(auth), channel.toUpperCase())
                .thenReturn(ApiResponse.success("Test notification sent"));
    }

    private UUID userId(Authentication auth) {
        return UUID.fromString(auth.getName());
    }
}
