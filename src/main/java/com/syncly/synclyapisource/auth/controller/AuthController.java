package com.syncly.synclyapisource.auth.controller;

import com.syncly.synclyapisource.auth.dto.*;

import com.syncly.synclyapisource.auth.service.AuthService;
import com.syncly.synclyapisource.common.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public Mono<ApiResponse<TokenResponse>> register(@Valid @RequestBody RegisterRequest request) {
        return authService.register(request).map(ApiResponse::success);
    }

    @PostMapping("/login")
    public Mono<ApiResponse<TokenResponse>> login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request).map(ApiResponse::success);
    }

    @PostMapping("/refresh")
    public Mono<ApiResponse<TokenResponse>> refresh(
            @RequestHeader("X-Refresh-Token") String refreshToken) {
        return authService.refreshToken(refreshToken).map(ApiResponse::success);
    }

    @PutMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> changePassword(
            @Valid @RequestBody ChangePasswordRequest request,
            Authentication auth) {
        UUID userId = UUID.fromString(auth.getName());
        return authService.changePassword(userId, request);
    }

    @PostMapping("/forgot-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> forgotPassword(@Valid @RequestBody ForgotPasswordRequest request) {
        return authService.forgotPassword(request);
    }

    @PostMapping("/reset-password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> resetPassword(@Valid @RequestBody ResetPasswordRequest request) {
        return authService.resetPassword(request);
    }
}
