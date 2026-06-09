package com.syncly.synclyapisource.shop.service.impl;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.platform.Platform;
import com.syncly.synclyapisource.platform.PlatformAdapter;
import com.syncly.synclyapisource.platform.dto.PlatformTokenData;
import com.syncly.synclyapisource.shop.config.ShopeeProperties;
import com.syncly.synclyapisource.shop.config.TiktokProperties;
import com.syncly.synclyapisource.shop.dto.ConnectResponse;
import com.syncly.synclyapisource.shop.dto.ShopResponse;
import com.syncly.synclyapisource.shop.entity.Shop;
import com.syncly.synclyapisource.shop.repository.ShopRepository;
import com.syncly.synclyapisource.shop.service.ShopService;
import com.syncly.synclyapisource.shop.service.TokenEncryptionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
public class ShopServiceImpl implements ShopService {

    private static final String STATE_KEY_PREFIX  = "oauth:state:";
    private static final Duration STATE_TTL        = Duration.ofMinutes(10);
    private static final String SHOP_STATUS_ACTIVE = "ACTIVE";
    private static final String SHOP_STATUS_REVOKED = "REVOKED";

    private final Map<Platform, PlatformAdapter> adapters;
    private final ShopRepository shopRepository;
    private final TokenEncryptionService encryptionService;
    private final ReactiveStringRedisTemplate redisTemplate;
    private final ShopeeProperties shopeeProperties;
    private final TiktokProperties tiktokProperties;

    public ShopServiceImpl(
            List<PlatformAdapter> adapterList,
            ShopRepository shopRepository,
            TokenEncryptionService encryptionService,
            ReactiveStringRedisTemplate redisTemplate,
            ShopeeProperties shopeeProperties,
            TiktokProperties tiktokProperties) {
        this.adapters           = adapterList.stream()
                .collect(Collectors.toMap(PlatformAdapter::getPlatform, Function.identity()));
        this.shopRepository     = shopRepository;
        this.encryptionService  = encryptionService;
        this.redisTemplate      = redisTemplate;
        this.shopeeProperties   = shopeeProperties;
        this.tiktokProperties   = tiktokProperties;
    }

    @Override
    public Mono<ConnectResponse> getAuthorizationUrl(Platform platform, UUID userId) {
        PlatformAdapter adapter = resolveAdapter(platform);
        String state = UUID.randomUUID().toString();
        String redirectUri = getRedirectUri(platform);

        return redisTemplate.opsForValue()
                .set(STATE_KEY_PREFIX + state, userId.toString(), STATE_TTL)
                .map(ok -> ConnectResponse.builder()
                        .authorizationUrl(adapter.buildAuthorizationUrl(state, redirectUri))
                        .build());
    }

    @Override
    public Mono<ShopResponse> handleCallback(Platform platform, String code, String state, String platformShopId) {
        return resolveState(state)
                .flatMap(userId -> {
                    PlatformAdapter adapter = resolveAdapter(platform);
                    String shopIdForExchange = platformShopId != null ? platformShopId : "";

                    return adapter.exchangeToken(code, shopIdForExchange)
                            .flatMap(tokenData -> upsertShop(userId, platform, tokenData));
                });
    }

    @Override
    public Flux<ShopResponse> getShops(UUID userId) {
        return shopRepository.findByUserIdAndDeletedAtIsNull(userId)
                .map(this::toResponse);
    }

    @Override
    public Mono<Void> disconnectShop(UUID shopId, UUID userId) {
        return shopRepository.findByIdAndUserIdAndDeletedAtIsNull(shopId, userId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.SHOP_NOT_FOUND)))
                .flatMap(shop -> {
                    shop.setStatus(SHOP_STATUS_REVOKED);
                    shop.setDeletedAt(OffsetDateTime.now());
                    shop.setUpdatedAt(OffsetDateTime.now());
                    return shopRepository.save(shop);
                })
                .then();
    }

    @Override
    public Mono<Void> refreshShopToken(UUID shopId) {
        return shopRepository.findById(shopId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.SHOP_NOT_FOUND)))
                .flatMap(shop -> {
                    Platform platform = Platform.valueOf(shop.getPlatform());
                    PlatformAdapter adapter = resolveAdapter(platform);
                    String decryptedRefresh = encryptionService.decrypt(shop.getRefreshToken());

                    return adapter.refreshToken(decryptedRefresh, shop.getPlatformShopId())
                            .flatMap(tokenData -> {
                                shop.setAccessToken(encryptionService.encrypt(tokenData.getAccessToken()));
                                shop.setRefreshToken(encryptionService.encrypt(tokenData.getRefreshToken()));
                                shop.setTokenExpiresAt(tokenData.getExpiresAt());
                                shop.setStatus(SHOP_STATUS_ACTIVE);
                                shop.setUpdatedAt(OffsetDateTime.now());
                                return shopRepository.save(shop);
                            });
                })
                .doOnError(e -> log.error("Token refresh failed for shop {}", shopId, e))
                .then();
    }

    // ── Private helpers ──────────────────────────────────────────────────────

    private Mono<UUID> resolveState(String state) {
        if (state == null || state.isBlank()) {
            return Mono.error(new AppException(ErrorCode.OAUTH_STATE_INVALID));
        }
        return redisTemplate.opsForValue()
                .getAndDelete(STATE_KEY_PREFIX + state)
                .map(UUID::fromString)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.OAUTH_STATE_INVALID)));
    }

    private Mono<ShopResponse> upsertShop(UUID userId, Platform platform, PlatformTokenData tokenData) {
        return shopRepository.findByUserIdAndPlatformAndPlatformShopIdAndDeletedAtIsNull(
                        userId, platform.name(), tokenData.getPlatformShopId())
                .flatMap(existing -> {
                    existing.setAccessToken(encryptionService.encrypt(tokenData.getAccessToken()));
                    existing.setRefreshToken(encryptionService.encrypt(tokenData.getRefreshToken()));
                    existing.setShopCipher(tokenData.getShopCipher());
                    existing.setTokenExpiresAt(tokenData.getExpiresAt());
                    existing.setStatus(SHOP_STATUS_ACTIVE);
                    existing.setUpdatedAt(OffsetDateTime.now());
                    return shopRepository.save(existing);
                })
                .switchIfEmpty(Mono.defer(() -> {
                    Shop shop = Shop.builder()
                            .id(UUID.randomUUID())
                            .userId(userId)
                            .platform(platform.name())
                            .platformShopId(tokenData.getPlatformShopId())
                            .shopName(tokenData.getShopName())
                            .accessToken(encryptionService.encrypt(tokenData.getAccessToken()))
                            .refreshToken(encryptionService.encrypt(tokenData.getRefreshToken()))
                            .shopCipher(tokenData.getShopCipher())
                            .tokenExpiresAt(tokenData.getExpiresAt())
                            .status(SHOP_STATUS_ACTIVE)
                            .createdAt(OffsetDateTime.now())
                            .updatedAt(OffsetDateTime.now())
                            .build();
                    return shopRepository.save(shop);
                }))
                .map(this::toResponse);
    }

    private PlatformAdapter resolveAdapter(Platform platform) {
        PlatformAdapter adapter = adapters.get(platform);
        if (adapter == null) {
            throw new AppException(ErrorCode.PLATFORM_NOT_SUPPORTED);
        }
        return adapter;
    }

    private String getRedirectUri(Platform platform) {
        return switch (platform) {
            case SHOPEE -> shopeeProperties.getRedirectUrl();
            case TIKTOK -> tiktokProperties.getRedirectUrl();
        };
    }

    private ShopResponse toResponse(Shop shop) {
        return ShopResponse.builder()
                .id(shop.getId())
                .platform(shop.getPlatform())
                .platformShopId(shop.getPlatformShopId())
                .shopName(shop.getShopName())
                .status(shop.getStatus())
                .tokenExpiresAt(shop.getTokenExpiresAt())
                .createdAt(shop.getCreatedAt())
                .build();
    }
}
