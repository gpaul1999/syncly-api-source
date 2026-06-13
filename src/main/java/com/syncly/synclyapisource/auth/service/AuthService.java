package com.syncly.synclyapisource.auth.service;

import com.syncly.synclyapisource.auth.dto.*;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface AuthService {

    Mono<TokenResponse> register(RegisterRequest request);

    Mono<TokenResponse> login(LoginRequest request);

    Mono<TokenResponse> refreshToken(String refreshToken);

    Mono<Void> changePassword(UUID userId, ChangePasswordRequest request);

    Mono<Void> forgotPassword(ForgotPasswordRequest request);

    Mono<Void> resetPassword(ResetPasswordRequest request);

    Mono<UserProfileResponse> getProfile(UUID userId);

    Mono<UserProfileResponse> updateProfile(UUID userId, UpdateProfileRequest request);
}
