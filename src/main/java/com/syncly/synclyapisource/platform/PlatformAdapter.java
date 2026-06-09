package com.syncly.synclyapisource.platform;

import com.syncly.synclyapisource.platform.dto.OrderSyncFilter;
import com.syncly.synclyapisource.platform.dto.PlatformOrder;
import com.syncly.synclyapisource.platform.dto.PlatformTokenData;
import com.syncly.synclyapisource.platform.dto.ShopCredentials;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

/**
 * Abstraction over all e-commerce platform APIs.
 * Each platform (Shopee, TikTok) implements this interface so the rest of
 * the application stays decoupled from platform-specific details.
 */
public interface PlatformAdapter {

    /** Identifies which platform this adapter handles. */
    Platform getPlatform();

    /**
     * Builds the OAuth authorization URL to redirect the seller to.
     *
     * @param state       random state string for CSRF protection
     * @param redirectUri callback URL registered in the platform app
     */
    String buildAuthorizationUrl(String state, String redirectUri);

    /**
     * Exchanges an authorization code for access + refresh tokens.
     *
     * @param code   the authorization code received from the platform callback
     * @param shopId the platform-specific shop identifier (required by some platforms)
     */
    Mono<PlatformTokenData> exchangeToken(String code, String shopId);

    /**
     * Refreshes an expired access token.
     *
     * @param refreshToken the stored refresh token (decrypted)
     * @param shopId       the platform-specific shop identifier
     */
    Mono<PlatformTokenData> refreshToken(String refreshToken, String shopId);

    /**
     * Verifies the HMAC-SHA256 signature of an incoming webhook payload.
     *
     * @param payload   raw request body as string
     * @param signature signature header sent by the platform
     * @param secret    the app's partner key / webhook secret
     */
    boolean verifyWebhookSignature(String payload, String signature, String secret);

    /**
     * Fetches orders from the platform within the given time range.
     * Handles pagination internally; returns a continuous stream of orders.
     *
     * @param credentials decrypted shop credentials
     * @param filter      time range and optional platform status filter
     */
    Flux<PlatformOrder> getOrders(ShopCredentials credentials, OrderSyncFilter filter);

    /**
     * Fetches a single order's full detail from the platform.
     *
     * @param credentials      decrypted shop credentials
     * @param platformOrderId  the platform-native order identifier
     */
    Mono<PlatformOrder> getOrderDetail(ShopCredentials credentials, String platformOrderId);
}
