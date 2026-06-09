package com.syncly.synclyapisource.shop.service;

import com.syncly.synclyapisource.platform.Platform;
import com.syncly.synclyapisource.shop.dto.ConnectResponse;
import com.syncly.synclyapisource.shop.dto.ShopResponse;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface ShopService {

    /** Generates and returns the platform OAuth authorization URL for the current user. */
    Mono<ConnectResponse> getAuthorizationUrl(Platform platform, UUID userId);

    /**
     * Handles the OAuth callback: exchanges code for tokens, encrypts them, upserts the shop.
     *
     * @param platform       the platform that redirected back
     * @param code           authorization code from the platform
     * @param state          state nonce — used to resolve the userId from Redis
     * @param platformShopId shop_id param from the callback (Shopee only; null for TikTok)
     */
    Mono<ShopResponse> handleCallback(Platform platform, String code, String state, String platformShopId);

    /** Returns all active shops connected by this user. */
    Flux<ShopResponse> getShops(UUID userId);

    /** Soft-deletes the shop and marks it REVOKED. */
    Mono<Void> disconnectShop(UUID shopId, UUID userId);

    /** Manually refreshes a shop token (also called by the scheduler). */
    Mono<Void> refreshShopToken(UUID shopId);
}
