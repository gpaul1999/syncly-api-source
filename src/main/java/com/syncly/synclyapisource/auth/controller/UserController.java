package com.syncly.synclyapisource.auth.controller;

import com.syncly.synclyapisource.auth.dto.UpdateProfileRequest;
import com.syncly.synclyapisource.auth.dto.UserProfileResponse;
import com.syncly.synclyapisource.auth.service.AuthService;
import com.syncly.synclyapisource.common.response.ApiResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/users")
@RequiredArgsConstructor
public class UserController {

    private final AuthService authService;

    @GetMapping("/me")
    public Mono<ApiResponse<UserProfileResponse>> getProfile(Authentication auth) {
        UUID userId = UUID.fromString(auth.getName());
        return authService.getProfile(userId).map(ApiResponse::success);
    }

    @PutMapping("/me")
    public Mono<ApiResponse<UserProfileResponse>> updateProfile(
            @Valid @RequestBody UpdateProfileRequest request,
            Authentication auth) {
        UUID userId = UUID.fromString(auth.getName());
        return authService.updateProfile(userId, request).map(ApiResponse::success);
    }
}
