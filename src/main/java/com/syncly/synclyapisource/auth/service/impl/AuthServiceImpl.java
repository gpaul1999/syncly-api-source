package com.syncly.synclyapisource.auth.service.impl;

import com.syncly.synclyapisource.auth.dto.*;
import com.syncly.synclyapisource.auth.entity.User;
import com.syncly.synclyapisource.auth.repository.UserRepository;
import com.syncly.synclyapisource.auth.security.JwtUtil;
import com.syncly.synclyapisource.auth.service.AuthService;
import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;

    @Override
    public Mono<TokenResponse> register(RegisterRequest request) {
        return userRepository.existsByEmail(request.getEmail())
                .flatMap(exists -> {
                    if (exists) {
                        return Mono.error(new AppException(ErrorCode.AUTH_EMAIL_ALREADY_EXISTS));
                    }
                    User user = User.builder()
                            .id(UUID.randomUUID())
                            .email(request.getEmail())
                            .passwordHash(passwordEncoder.encode(request.getPassword()))
                            .plan("free")
                            .createdAt(OffsetDateTime.now())
                            .updatedAt(OffsetDateTime.now())
                            .build();
                    return userRepository.save(user);
                })
                .map(this::buildTokenResponse);
    }

    @Override
    public Mono<TokenResponse> login(LoginRequest request) {
        return userRepository.findByEmailAndDeletedAtIsNull(request.getEmail())
                .filter(user -> passwordEncoder.matches(request.getPassword(), user.getPasswordHash()))
                .map(this::buildTokenResponse)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.AUTH_INVALID_CREDENTIALS)));
    }

    @Override
    public Mono<TokenResponse> refreshToken(String refreshToken) {
        return Mono.fromCallable(() -> jwtUtil.validateRefreshToken(refreshToken))
                .onErrorMap(e -> new AppException(ErrorCode.AUTH_TOKEN_INVALID))
                .flatMap(userId -> userRepository.findById(UUID.fromString(userId)))
                .filter(user -> user.getDeletedAt() == null)
                .map(this::buildTokenResponse)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.AUTH_TOKEN_INVALID)));
    }

    @Override
    public Mono<Void> changePassword(UUID userId, ChangePasswordRequest request) {
        if (request.getCurrentPassword().equals(request.getNewPassword())) {
            return Mono.error(new AppException(ErrorCode.AUTH_SAME_PASSWORD));
        }
        return userRepository.findById(userId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.AUTH_USER_NOT_FOUND)))
                .flatMap(user -> {
                    if (!passwordEncoder.matches(request.getCurrentPassword(), user.getPasswordHash())) {
                        return Mono.error(new AppException(ErrorCode.AUTH_WRONG_CURRENT_PASSWORD));
                    }
                    user.setPasswordHash(passwordEncoder.encode(request.getNewPassword()));
                    user.setUpdatedAt(OffsetDateTime.now());
                    return userRepository.save(user);
                })
                .then();
    }

    @Override
    public Mono<UserProfileResponse> getProfile(UUID userId) {
        return userRepository.findById(userId)
                .filter(u -> u.getDeletedAt() == null)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.AUTH_USER_NOT_FOUND)))
                .map(UserProfileResponse::from);
    }

    @Override
    public Mono<UserProfileResponse> updateProfile(UUID userId, UpdateProfileRequest request) {
        return userRepository.findById(userId)
                .filter(u -> u.getDeletedAt() == null)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.AUTH_USER_NOT_FOUND)))
                .flatMap(user -> {
                    if (user.getEmail().equalsIgnoreCase(request.getEmail())) {
                        return Mono.just(user);
                    }
                    return userRepository.existsByEmail(request.getEmail())
                            .flatMap(exists -> {
                                if (exists) {
                                    return Mono.error(new AppException(ErrorCode.AUTH_EMAIL_ALREADY_EXISTS));
                                }
                                user.setEmail(request.getEmail());
                                user.setUpdatedAt(OffsetDateTime.now());
                                return userRepository.save(user);
                            });
                })
                .map(UserProfileResponse::from);
    }

    private TokenResponse buildTokenResponse(User user) {
        return TokenResponse.builder()
                .accessToken(jwtUtil.generateAccessToken(user.getId().toString()))
                .refreshToken(jwtUtil.generateRefreshToken(user.getId().toString()))
                .expiresIn(jwtUtil.getAccessExpiresIn())
                .build();
    }
}
