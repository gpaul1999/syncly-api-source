package com.syncly.synclyapisource.platform.tiktok;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.common.util.SignatureUtil;
import com.syncly.synclyapisource.order.util.PlatformStatusMapper;
import com.syncly.synclyapisource.platform.Platform;
import com.syncly.synclyapisource.platform.PlatformAdapter;
import com.syncly.synclyapisource.platform.dto.*;
import com.syncly.synclyapisource.platform.tiktok.dto.TiktokOrderListResponse;
import com.syncly.synclyapisource.platform.tiktok.dto.TiktokTokenResponse;
import com.syncly.synclyapisource.shop.config.TiktokProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class TiktokAdapter implements PlatformAdapter {

    private static final int PAGE_SIZE = 50;

    private final TiktokProperties properties;

    @Qualifier("tiktokWebClient")
    private final WebClient webClient;

    @Override
    public Platform getPlatform() {
        return Platform.TIKTOK;
    }

    @Override
    public String buildAuthorizationUrl(String state, String redirectUri) {
        return properties.getAuthBaseUrl() + "/pc/shop-authorize"
                + "?app_key=" + properties.getAppKey()
                + "&redirect_uri=" + URLEncoder.encode(redirectUri, StandardCharsets.UTF_8)
                + "&state=" + state;
    }

    @Override
    public Mono<PlatformTokenData> exchangeToken(String code, String shopId) {
        Map<String, Object> body = Map.of(
                "app_key", properties.getAppKey(),
                "app_secret", properties.getAppSecret(),
                "auth_code", code,
                "grant_type", "authorized_code"
        );

        return webClient.post()
                .uri("/api/v2/token/get")
                .bodyValue(body)
                .retrieve()
                .onStatus(HttpStatusCode::isError, resp ->
                        resp.bodyToMono(String.class)
                                .flatMap(b -> Mono.error(new AppException(ErrorCode.PLATFORM_API_ERROR,
                                        "TikTok API error: " + b))))
                .bodyToMono(TiktokTokenResponse.class)
                .flatMap(resp -> {
                    if (!resp.isSuccess()) {
                        return Mono.error(new AppException(ErrorCode.PLATFORM_API_ERROR, resp.getMessage()));
                    }
                    TiktokTokenResponse.TokenData data = resp.getData();

                    String resolvedShopId = "";
                    String shopName = data.getSellerName();
                    String shopCipher = "";

                    if (!CollectionUtils.isEmpty(data.getAuthorizedShops())) {
                        TiktokTokenResponse.AuthorizedShop first = data.getAuthorizedShops().get(0);
                        resolvedShopId = first.getShopId();
                        shopName = first.getShopName();
                        shopCipher = first.getShopCipher();
                    }

                    return Mono.just(PlatformTokenData.builder()
                            .accessToken(data.getAccessToken())
                            .refreshToken(data.getRefreshToken())
                            .shopCipher(shopCipher)
                            .platformShopId(resolvedShopId)
                            .shopName(shopName)
                            .expiresIn(data.getAccessTokenExpireIn())
                            .expiresAt(OffsetDateTime.now().plusSeconds(data.getAccessTokenExpireIn()))
                            .build());
                });
    }

    @Override
    public Mono<PlatformTokenData> refreshToken(String refreshToken, String shopId) {
        Map<String, Object> body = Map.of(
                "app_key", properties.getAppKey(),
                "app_secret", properties.getAppSecret(),
                "refresh_token", refreshToken,
                "grant_type", "refresh_token"
        );

        return webClient.post()
                .uri("/api/v2/token/refresh")
                .bodyValue(body)
                .retrieve()
                .onStatus(HttpStatusCode::isError, resp ->
                        resp.bodyToMono(String.class)
                                .flatMap(b -> Mono.error(new AppException(ErrorCode.SHOP_TOKEN_EXPIRED,
                                        "TikTok refresh failed: " + b))))
                .bodyToMono(TiktokTokenResponse.class)
                .flatMap(resp -> {
                    if (!resp.isSuccess()) {
                        return Mono.error(new AppException(ErrorCode.SHOP_TOKEN_EXPIRED, resp.getMessage()));
                    }
                    TiktokTokenResponse.TokenData data = resp.getData();
                    return Mono.just(PlatformTokenData.builder()
                            .accessToken(data.getAccessToken())
                            .refreshToken(data.getRefreshToken())
                            .platformShopId(shopId)
                            .expiresIn(data.getAccessTokenExpireIn())
                            .expiresAt(OffsetDateTime.now().plusSeconds(data.getAccessTokenExpireIn()))
                            .build());
                });
    }

    @Override
    public boolean verifyWebhookSignature(String payload, String signature, String secret) {
        return SignatureUtil.verify(secret, payload, signature);
    }

    // ── Order APIs ──────────────────────────────────────────────────────────

    /**
     * TikTok orders endpoint returns orders with full detail in one call.
     * Paginates using next_page_token.
     */
    @Override
    public Flux<PlatformOrder> getOrders(ShopCredentials credentials, OrderSyncFilter filter) {
        return fetchOrderPage(credentials, filter, null)
                .expand(resp -> {
                    if (!resp.isSuccess() || resp.getData() == null
                            || resp.getData().getNextPageToken() == null
                            || resp.getData().getNextPageToken().isBlank()) {
                        return Mono.empty();
                    }
                    return fetchOrderPage(credentials, filter, resp.getData().getNextPageToken());
                })
                .flatMap(resp -> {
                    if (!resp.isSuccess() || resp.getData() == null
                            || CollectionUtils.isEmpty(resp.getData().getOrders())) {
                        return Flux.<PlatformOrder>empty();
                    }
                    return Flux.fromIterable(resp.getData().getOrders())
                            .map(this::mapToPlatformOrder);
                });
    }

    @Override
    public Mono<PlatformOrder> getOrderDetail(ShopCredentials credentials, String platformOrderId) {
        long timestamp = currentTimestamp();
        String path = "/api/orders/" + platformOrderId;

        // Sorted params for signing
        TreeMap<String, String> params = new TreeMap<>();
        params.put("app_key", properties.getAppKey());
        params.put("shop_cipher", credentials.getShopCipher() != null ? credentials.getShopCipher() : "");
        params.put("timestamp", String.valueOf(timestamp));
        String sign = computeApiSign(path, params);

        return webClient.get()
                .uri(u -> {
                    var builder = u.path(path)
                            .queryParam("app_key", properties.getAppKey())
                            .queryParam("timestamp", timestamp)
                            .queryParam("sign", sign);
                    if (credentials.getShopCipher() != null) {
                        builder = builder.queryParam("shop_cipher", credentials.getShopCipher());
                    }
                    return builder.build();
                })
                .header("x-tts-access-token", credentials.getAccessToken())
                .retrieve()
                .onStatus(HttpStatusCode::isError, resp ->
                        resp.bodyToMono(String.class)
                                .flatMap(b -> Mono.error(new AppException(
                                        ErrorCode.PLATFORM_API_ERROR, "TikTok order detail error: " + b))))
                .bodyToMono(TiktokOrderListResponse.class)
                .flatMap(resp -> {
                    if (!resp.isSuccess() || resp.getData() == null
                            || CollectionUtils.isEmpty(resp.getData().getOrders())) {
                        return Mono.<PlatformOrder>error(new AppException(
                                ErrorCode.ORDER_NOT_FOUND, "Order not found on TikTok: " + platformOrderId));
                    }
                    return Mono.just(mapToPlatformOrder(resp.getData().getOrders().get(0)));
                });
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    private Mono<TiktokOrderListResponse> fetchOrderPage(
            ShopCredentials creds, OrderSyncFilter filter, String pageToken) {

        long timestamp = currentTimestamp();
        String path = "/api/orders/search";
        long createTimeGe = filter.getFrom().toEpochSecond();
        long createTimeLt = filter.getTo().toEpochSecond();

        TreeMap<String, String> params = new TreeMap<>();
        params.put("app_key", properties.getAppKey());
        params.put("timestamp", String.valueOf(timestamp));
        params.put("page_size", String.valueOf(PAGE_SIZE));
        params.put("create_time_ge", String.valueOf(createTimeGe));
        params.put("create_time_lt", String.valueOf(createTimeLt));
        if (creds.getShopCipher() != null) {
            params.put("shop_cipher", creds.getShopCipher());
        }
        if (pageToken != null && !pageToken.isBlank()) {
            params.put("page_token", pageToken);
        }
        String sign = computeApiSign(path, params);

        return webClient.get()
                .uri(u -> {
                    var builder = u.path(path)
                            .queryParam("app_key", properties.getAppKey())
                            .queryParam("timestamp", timestamp)
                            .queryParam("page_size", PAGE_SIZE)
                            .queryParam("create_time_ge", createTimeGe)
                            .queryParam("create_time_lt", createTimeLt)
                            .queryParam("sign", sign);
                    if (creds.getShopCipher() != null) {
                        builder = builder.queryParam("shop_cipher", creds.getShopCipher());
                    }
                    if (pageToken != null && !pageToken.isBlank()) {
                        builder = builder.queryParam("page_token", pageToken);
                    }
                    return builder.build();
                })
                .header("x-tts-access-token", creds.getAccessToken())
                .retrieve()
                .onStatus(HttpStatusCode::isError, resp ->
                        resp.bodyToMono(String.class)
                                .flatMap(b -> Mono.error(new AppException(
                                        ErrorCode.PLATFORM_API_ERROR, "TikTok order list error: " + b))))
                .bodyToMono(TiktokOrderListResponse.class)
                .defaultIfEmpty(new TiktokOrderListResponse());
    }

    private PlatformOrder mapToPlatformOrder(TiktokOrderListResponse.Order order) {
        List<PlatformOrderItem> items = CollectionUtils.isEmpty(order.getLineItems()) ? List.of() :
                order.getLineItems().stream()
                        .map(i -> {
                            BigDecimal price = i.getSalePrice() != null ? i.getSalePrice() : BigDecimal.ZERO;
                            return PlatformOrderItem.builder()
                                    .platformSku(i.getSkuId())
                                    .productName(i.getProductName())
                                    .quantity(i.getQuantity())
                                    .unitPrice(price)
                                    .totalPrice(price.multiply(BigDecimal.valueOf(i.getQuantity())))
                                    .build();
                        })
                        .collect(Collectors.toList());

        String buyerName = order.getRecipientAddress() != null
                ? order.getRecipientAddress().getName() : null;
        String buyerPhone = order.getRecipientAddress() != null
                ? order.getRecipientAddress().getPhoneNumber() : null;
        String address = order.getRecipientAddress() != null
                ? order.getRecipientAddress().getFullAddress() : null;

        BigDecimal total = BigDecimal.ZERO;
        try {
            if (order.getTotalAmount() != null) {
                total = new BigDecimal(order.getTotalAmount());
            }
        } catch (NumberFormatException ignored) {}

        return PlatformOrder.builder()
                .platformOrderId(order.getId())
                .platformStatus(order.getStatus())
                .synclyStatus(PlatformStatusMapper.fromTiktok(order.getStatus()))
                .totalAmount(total)
                .currency(order.getCurrency() != null ? order.getCurrency() : "VND")
                .buyerName(buyerName)
                .buyerPhone(buyerPhone)
                .shippingAddress(address)
                .paymentMethod(order.getPaymentMethodName())
                .note(order.getNote())
                .platformCreatedAt(
                        OffsetDateTime.ofInstant(Instant.ofEpochSecond(order.getCreateTime()), ZoneOffset.UTC))
                .items(items)
                .build();
    }

    /**
     * TikTok API signature: HMAC-SHA256(app_secret, app_secret + path + sorted_params_concat + app_secret)
     * where sorted_params_concat = key1value1key2value2... (alphabetically sorted, no separator).
     */
    private String computeApiSign(String path, TreeMap<String, String> sortedParams) {
        StringBuilder sb = new StringBuilder(properties.getAppSecret());
        sb.append(path);
        sortedParams.forEach((k, v) -> sb.append(k).append(v));
        sb.append(properties.getAppSecret());
        return SignatureUtil.hmacSha256Hex(properties.getAppSecret(), sb.toString());
    }

    private long currentTimestamp() {
        return System.currentTimeMillis() / 1000;
    }
}
