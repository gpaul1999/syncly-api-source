package com.syncly.synclyapisource.auth.service;

import com.syncly.synclyapisource.auth.dto.LoginRequest;
import com.syncly.synclyapisource.auth.dto.RegisterRequest;
import com.syncly.synclyapisource.auth.dto.TokenResponse;
import reactor.core.publisher.Mono;

public interface AuthService {

    Mono<TokenResponse> register(RegisterRequest request);

    Mono<TokenResponse> login(LoginRequest request);

    Mono<TokenResponse> refreshToken(String refreshToken);
}
