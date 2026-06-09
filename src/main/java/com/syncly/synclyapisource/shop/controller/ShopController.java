package com.syncly.synclyapisource.shop.controller;

import com.syncly.synclyapisource.auth.entity.User;
import com.syncly.synclyapisource.common.response.ApiResponse;
import com.syncly.synclyapisource.platform.Platform;
import com.syncly.synclyapisource.shop.dto.ConnectResponse;
import com.syncly.synclyapisource.shop.dto.ShopResponse;
import com.syncly.synclyapisource.shop.service.ShopService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/shops")
@RequiredArgsConstructor
public class ShopController {

    private final ShopService shopService;

    @GetMapping("/connect/{platform}")
    public Mono<ApiResponse<ConnectResponse>> connect(
            @PathVariable String platform,
            @AuthenticationPrincipal User user) {
        Platform p = Platform.valueOf(platform.toUpperCase());
        return shopService.getAuthorizationUrl(p, user.getId()).map(ApiResponse::success);
    }

    @GetMapping
    public Mono<ApiResponse<List<ShopResponse>>> getShops(@AuthenticationPrincipal User user) {
        return shopService.getShops(user.getId())
                .collectList()
                .map(ApiResponse::success);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public Mono<Void> disconnectShop(
            @PathVariable UUID id,
            @AuthenticationPrincipal User user) {
        return shopService.disconnectShop(id, user.getId());
    }
}
