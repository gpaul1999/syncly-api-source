package com.syncly.synclyapisource.auth.service;

import com.syncly.synclyapisource.auth.dto.ChangePasswordRequest;
import com.syncly.synclyapisource.auth.dto.LoginRequest;
import com.syncly.synclyapisource.auth.dto.RegisterRequest;
import com.syncly.synclyapisource.auth.dto.TokenResponse;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface AuthService {

    Mono<TokenResponse> register(RegisterRequest request);

    Mono<TokenResponse> login(LoginRequest request);

    Mono<TokenResponse> refreshToken(String refreshToken);

    Mono<Void> changePassword(UUID userId, ChangePasswordRequest request);
}
