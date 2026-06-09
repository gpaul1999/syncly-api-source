package com.syncly.synclyapisource.platform.shopee;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.common.util.SignatureUtil;
import com.syncly.synclyapisource.order.util.PlatformStatusMapper;
import com.syncly.synclyapisource.platform.Platform;
import com.syncly.synclyapisource.platform.PlatformAdapter;
import com.syncly.synclyapisource.platform.dto.*;
import com.syncly.synclyapisource.platform.shopee.dto.ShopeeOrderDetailResponse;
import com.syncly.synclyapisource.platform.shopee.dto.ShopeeOrderListResponse;
import com.syncly.synclyapisource.platform.shopee.dto.ShopeeTokenResponse;
import com.syncly.synclyapisource.shop.config.ShopeeProperties;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpStatusCode;
import org.springframework.stereotype.Component;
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
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class ShopeeAdapter implements PlatformAdapter {

    private static final int ORDER_LIST_PAGE_SIZE = 100;
    private static final int ORDER_DETAIL_BATCH_SIZE = 50;

    private final ShopeeProperties properties;

    @Qualifier("shopeeWebClient")
    private final WebClient webClient;

    @Override
    public Platform getPlatform() {
        return Platform.SHOPEE;
    }

    @Override
    public String buildAuthorizationUrl(String state, String redirectUri) {
        long timestamp = currentTimestamp();
        String path = "/api/v2/shop/auth_partner";
        String sign = signPublic(path, timestamp);

        String redirectWithState = redirectUri + "?state=" + state;
        return properties.getBaseUrl() + path
                + "?partner_id=" + properties.getPartnerId()
                + "&timestamp=" + timestamp
                + "&sign=" + sign
                + "&redirect=" + URLEncoder.encode(redirectWithState, StandardCharsets.UTF_8);
    }

    @Override
    public Mono<PlatformTokenData> exchangeToken(String code, String shopId) {
        long timestamp = currentTimestamp();
        String path = "/api/v2/auth/token/get";
        String sign = signPublic(path, timestamp);

        Map<String, Object> body = Map.of(
                "code", code,
                "shop_id", Long.parseLong(shopId),
                "partner_id", Long.parseLong(properties.getPartnerId())
        );

        return webClient.post()
                .uri(u -> u.path(path)
                        .queryParam("partner_id", properties.getPartnerId())
                        .queryParam("timestamp", timestamp)
                        .queryParam("sign", sign)
                        .build())
                .bodyValue(body)
                .retrieve()
                .onStatus(HttpStatusCode::isError, resp ->
                        resp.bodyToMono(String.class)
                                .flatMap(b -> Mono.error(new AppException(ErrorCode.PLATFORM_API_ERROR,
                                        "Shopee API error: " + b))))
                .bodyToMono(ShopeeTokenResponse.class)
                .flatMap(resp -> {
                    if (!resp.isSuccess()) {
                        return Mono.error(new AppException(ErrorCode.PLATFORM_API_ERROR, resp.getMessage()));
                    }
                    return Mono.just(PlatformTokenData.builder()
                            .accessToken(resp.getAccessToken())
                            .refreshToken(resp.getRefreshToken())
                            .platformShopId(String.valueOf(resp.getShopId()))
                            .expiresIn(resp.getExpireIn())
                            .expiresAt(OffsetDateTime.now().plusSeconds(resp.getExpireIn()))
                            .build());
                });
    }

    @Override
    public Mono<PlatformTokenData> refreshToken(String refreshToken, String shopId) {
        long timestamp = currentTimestamp();
        String path = "/api/v2/auth/access_token/get";
        String sign = signPublic(path, timestamp);

        Map<String, Object> body = Map.of(
                "refresh_token", refreshToken,
                "shop_id", Long.parseLong(shopId),
                "partner_id", Long.parseLong(properties.getPartnerId())
        );

        return webClient.post()
                .uri(u -> u.path(path)
                        .queryParam("partner_id", properties.getPartnerId())
                        .queryParam("timestamp", timestamp)
                        .queryParam("sign", sign)
                        .build())
                .bodyValue(body)
                .retrieve()
                .onStatus(HttpStatusCode::isError, resp ->
                        resp.bodyToMono(String.class)
                                .flatMap(b -> Mono.error(new AppException(ErrorCode.SHOP_TOKEN_EXPIRED,
                                        "Shopee refresh failed: " + b))))
                .bodyToMono(ShopeeTokenResponse.class)
                .flatMap(resp -> {
                    if (!resp.isSuccess()) {
                        return Mono.error(new AppException(ErrorCode.SHOP_TOKEN_EXPIRED, resp.getMessage()));
                    }
                    return Mono.just(PlatformTokenData.builder()
                            .accessToken(resp.getAccessToken())
                            .refreshToken(resp.getRefreshToken())
                            .platformShopId(shopId)
                            .expiresIn(resp.getExpireIn())
                            .expiresAt(OffsetDateTime.now().plusSeconds(resp.getExpireIn()))
                            .build());
                });
    }

    @Override
    public boolean verifyWebhookSignature(String payload, String signature, String secret) {
        return SignatureUtil.verify(secret, payload, signature);
    }

    // ── Order APIs ──────────────────────────────────────────────────────────

    /**
     * Fetches all orders in the given time range from Shopee.
     * Step 1: paginate through get_order_list to collect order SNs.
     * Step 2: batch-call get_order_detail (max 50 SNs per call).
     */
    @Override
    public Flux<PlatformOrder> getOrders(ShopCredentials credentials, OrderSyncFilter filter) {
        return fetchOrderSnPages(credentials, filter, "")
                .expand(page -> {
                    if (!page.isSuccess() || page.getResponse() == null
                            || !page.getResponse().isMore()) {
                        return Mono.empty();
                    }
                    return fetchOrderSnPages(credentials, filter, page.getResponse().getNextCursor());
                })
                .flatMap(page -> {
                    if (page.getResponse() == null
                            || page.getResponse().getOrderList() == null
                            || page.getResponse().getOrderList().isEmpty()) {
                        return Flux.empty();
                    }
                    List<String> sns = page.getResponse().getOrderList().stream()
                            .map(ShopeeOrderListResponse.OrderEntry::getOrderSn)
                            .collect(Collectors.toList());
                    return fetchOrderDetailsInBatches(credentials, sns);
                });
    }

    @Override
    public Mono<PlatformOrder> getOrderDetail(ShopCredentials credentials, String platformOrderId) {
        return fetchOrderDetailsInBatches(credentials, List.of(platformOrderId))
                .next();
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    private Mono<ShopeeOrderListResponse> fetchOrderSnPages(
            ShopCredentials creds, OrderSyncFilter filter, String cursor) {

        long timestamp = currentTimestamp();
        String path = "/api/v2/order/get_order_list";
        String sign = signAuthenticated(path, timestamp, creds.getAccessToken(), creds.getPlatformShopId());

        long timeFrom = filter.getFrom().toEpochSecond();
        long timeTo = filter.getTo().toEpochSecond();

        return webClient.post()
                .uri(u -> {
                    var builder = u.path(path)
                            .queryParam("partner_id", properties.getPartnerId())
                            .queryParam("timestamp", timestamp)
                            .queryParam("access_token", creds.getAccessToken())
                            .queryParam("shop_id", creds.getPlatformShopId())
                            .queryParam("sign", sign);
                    return builder.build();
                })
                .bodyValue(buildOrderListBody(timeFrom, timeTo, cursor))
                .retrieve()
                .onStatus(HttpStatusCode::isError, resp ->
                        resp.bodyToMono(String.class)
                                .flatMap(b -> Mono.error(new AppException(
                                        ErrorCode.PLATFORM_API_ERROR, "Shopee order list error: " + b))))
                .bodyToMono(ShopeeOrderListResponse.class);
    }

    private Map<String, Object> buildOrderListBody(long timeFrom, long timeTo, String cursor) {
        var body = new java.util.HashMap<String, Object>();
        body.put("time_range_field", "create_time");
        body.put("time_from", timeFrom);
        body.put("time_to", timeTo);
        body.put("page_size", ORDER_LIST_PAGE_SIZE);
        body.put("response_optional_fields", "order_status");
        if (cursor != null && !cursor.isBlank()) {
            body.put("cursor", cursor);
        }
        return body;
    }

    private Flux<PlatformOrder> fetchOrderDetailsInBatches(ShopCredentials creds, List<String> orderSns) {
        // Partition into batches of ORDER_DETAIL_BATCH_SIZE
        return Flux.fromIterable(partition(orderSns, ORDER_DETAIL_BATCH_SIZE))
                .flatMap(batch -> fetchOrderDetailBatch(creds, batch));
    }

    private Flux<PlatformOrder> fetchOrderDetailBatch(ShopCredentials creds, List<String> batch) {
        long timestamp = currentTimestamp();
        String path = "/api/v2/order/get_order_detail";
        String sign = signAuthenticated(path, timestamp, creds.getAccessToken(), creds.getPlatformShopId());

        Map<String, Object> body = Map.of(
                "order_sn_list", batch,
                "response_optional_fields",
                "buyer_user_id,item_list,recipient_address,payment_method,note"
        );

        return webClient.post()
                .uri(u -> u.path(path)
                        .queryParam("partner_id", properties.getPartnerId())
                        .queryParam("timestamp", timestamp)
                        .queryParam("access_token", creds.getAccessToken())
                        .queryParam("shop_id", creds.getPlatformShopId())
                        .queryParam("sign", sign)
                        .build())
                .bodyValue(body)
                .retrieve()
                .onStatus(HttpStatusCode::isError, resp ->
                        resp.bodyToMono(String.class)
                                .flatMap(b -> Mono.error(new AppException(
                                        ErrorCode.PLATFORM_API_ERROR, "Shopee order detail error: " + b))))
                .bodyToMono(ShopeeOrderDetailResponse.class)
                .flatMapMany(resp -> {
                    if (!resp.isSuccess() || resp.getResponse() == null) {
                        return Flux.empty();
                    }
                    return Flux.fromIterable(resp.getResponse().getOrderList())
                            .map(this::mapToplatformOrder);
                });
    }

    private PlatformOrder mapToplatformOrder(ShopeeOrderDetailResponse.OrderDetail detail) {
        List<PlatformOrderItem> items = detail.getItemList() == null ? List.of() :
                detail.getItemList().stream()
                        .map(i -> PlatformOrderItem.builder()
                                .platformSku(i.getItemSku())
                                .productName(i.getItemName())
                                .quantity(i.getModelQuantityPurchased())
                                .unitPrice(i.getModelDiscountedPrice())
                                .totalPrice(i.getModelDiscountedPrice()
                                        .multiply(BigDecimal.valueOf(i.getModelQuantityPurchased())))
                                .build())
                        .collect(Collectors.toList());

        String address = detail.getRecipientAddress() != null
                ? detail.getRecipientAddress().getFullAddress() : null;
        String buyerName = detail.getRecipientAddress() != null
                ? detail.getRecipientAddress().getName() : null;
        String buyerPhone = detail.getRecipientAddress() != null
                ? detail.getRecipientAddress().getPhone() : null;

        return PlatformOrder.builder()
                .platformOrderId(detail.getOrderSn())
                .platformStatus(detail.getOrderStatus())
                .synclyStatus(PlatformStatusMapper.fromShopee(detail.getOrderStatus()))
                .totalAmount(detail.getTotalAmount())
                .currency(detail.getCurrency() != null ? detail.getCurrency() : "VND")
                .buyerName(buyerName)
                .buyerPhone(buyerPhone)
                .shippingAddress(address)
                .paymentMethod(detail.getPaymentMethod())
                .note(detail.getNote())
                .platformCreatedAt(
                        OffsetDateTime.ofInstant(Instant.ofEpochSecond(detail.getCreateTime()), ZoneOffset.UTC))
                .items(items)
                .build();
    }

    /** Signature for unauthenticated (public) Shopee API calls. */
    private String signPublic(String path, long timestamp) {
        String base = properties.getPartnerId() + path + timestamp;
        return SignatureUtil.hmacSha256Hex(properties.getPartnerKey(), base);
    }

    /** Signature for authenticated (shop-level) Shopee API calls. */
    private String signAuthenticated(String path, long timestamp, String accessToken, String shopId) {
        String base = properties.getPartnerId() + path + timestamp + accessToken + shopId;
        return SignatureUtil.hmacSha256Hex(properties.getPartnerKey(), base);
    }

    private long currentTimestamp() {
        return System.currentTimeMillis() / 1000;
    }

    private static <T> List<List<T>> partition(List<T> list, int size) {
        var result = new java.util.ArrayList<List<T>>();
        for (int i = 0; i < list.size(); i += size) {
            result.add(list.subList(i, Math.min(i + size, list.size())));
        }
        return result;
    }
}
