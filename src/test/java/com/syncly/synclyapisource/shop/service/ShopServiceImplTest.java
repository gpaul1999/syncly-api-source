package com.syncly.synclyapisource.shop.service;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.platform.Platform;
import com.syncly.synclyapisource.platform.PlatformAdapter;
import com.syncly.synclyapisource.platform.dto.PlatformTokenData;
import com.syncly.synclyapisource.shop.config.ShopeeProperties;
import com.syncly.synclyapisource.shop.config.TiktokProperties;
import com.syncly.synclyapisource.shop.dto.ConnectResponse;
import com.syncly.synclyapisource.shop.entity.Shop;
import com.syncly.synclyapisource.shop.repository.ShopRepository;
import com.syncly.synclyapisource.shop.service.impl.ShopServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class ShopServiceImplTest {

    @Mock private ShopRepository                  shopRepository;
    @Mock private TokenEncryptionService          encryptionService;
    @Mock private ReactiveStringRedisTemplate     redisTemplate;
    @Mock private ReactiveValueOperations<String, String> valueOps;
    @Mock private ShopeeProperties                shopeeProperties;
    @Mock private TiktokProperties                tiktokProperties;
    @Mock private PlatformAdapter                 shopeeAdapter;
    @Mock private PlatformAdapter                 tiktokAdapter;

    private ShopServiceImpl shopService;

    private final UUID userId = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        lenient().when(shopeeAdapter.getPlatform()).thenReturn(Platform.SHOPEE);
        lenient().when(tiktokAdapter.getPlatform()).thenReturn(Platform.TIKTOK);
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOps);

        shopService = new ShopServiceImpl(
                List.of(shopeeAdapter, tiktokAdapter),
                shopRepository,
                encryptionService,
                redisTemplate,
                shopeeProperties,
                tiktokProperties);
    }

    // ── getAuthorizationUrl ───────────────────────────────────────────────────

    @Test
    void getAuthorizationUrl_shopee_storesStateInRedisAndReturnsUrl() {
        when(shopeeProperties.getRedirectUrl()).thenReturn("https://example.com/callback");
        when(shopeeAdapter.buildAuthorizationUrl(anyString(), anyString()))
                .thenReturn("https://shopee.com/auth?state=xxx");
        when(valueOps.set(anyString(), eq(userId.toString()), any(Duration.class)))
                .thenReturn(Mono.just(true));

        StepVerifier.create(shopService.getAuthorizationUrl(Platform.SHOPEE, userId))
                .assertNext(r -> assertThat(r.getAuthorizationUrl()).contains("shopee.com"))
                .verifyComplete();

        verify(valueOps).set(startsWith("oauth:state:"), eq(userId.toString()), eq(Duration.ofMinutes(10)));
    }

    // ── handleCallback ────────────────────────────────────────────────────────

    @Test
    void handleCallback_withValidState_upsertShopAndReturnsResponse() {
        String state = UUID.randomUUID().toString();
        PlatformTokenData tokenData = PlatformTokenData.builder()
                .accessToken("access")
                .refreshToken("refresh")
                .platformShopId("shop-123")
                .shopName("Test Shop")
                .expiresAt(OffsetDateTime.now().plusHours(4))
                .expiresIn(14400L)
                .build();

        when(valueOps.getAndDelete("oauth:state:" + state)).thenReturn(Mono.just(userId.toString()));
        when(shopeeAdapter.exchangeToken("auth-code", "shop-123")).thenReturn(Mono.just(tokenData));
        when(shopRepository.findByUserIdAndPlatformAndPlatformShopIdAndDeletedAtIsNull(
                userId, "SHOPEE", "shop-123")).thenReturn(Mono.empty());
        when(encryptionService.encrypt("access")).thenReturn("enc-access");
        when(encryptionService.encrypt("refresh")).thenReturn("enc-refresh");
        when(shopRepository.save(any(Shop.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(shopService.handleCallback(Platform.SHOPEE, "auth-code", state, "shop-123"))
                .assertNext(r -> {
                    assertThat(r.getPlatformShopId()).isEqualTo("shop-123");
                    assertThat(r.getShopName()).isEqualTo("Test Shop");
                })
                .verifyComplete();
    }

    @Test
    void handleCallback_withInvalidState_throwsOauthStateInvalid() {
        when(valueOps.getAndDelete(anyString())).thenReturn(Mono.empty());

        StepVerifier.create(shopService.handleCallback(Platform.SHOPEE, "code", "invalid-state", null))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.OAUTH_STATE_INVALID)
                .verify();
    }

    @Test
    void handleCallback_withNullState_throwsOauthStateInvalid() {
        StepVerifier.create(shopService.handleCallback(Platform.SHOPEE, "code", null, null))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.OAUTH_STATE_INVALID)
                .verify();
    }

    // ── disconnectShop ────────────────────────────────────────────────────────

    @Test
    void disconnectShop_withOwnedShop_softDeletesAndRevokes() {
        UUID shopId = UUID.randomUUID();
        Shop shop = activeShop(shopId, userId);

        when(shopRepository.findByIdAndUserIdAndDeletedAtIsNull(shopId, userId))
                .thenReturn(Mono.just(shop));
        when(shopRepository.save(any(Shop.class))).thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(shopService.disconnectShop(shopId, userId))
                .verifyComplete();

        verify(shopRepository).save(argThat(s ->
                s.getDeletedAt() != null && "REVOKED".equals(s.getStatus())));
    }

    @Test
    void disconnectShop_withNotOwnedShop_throwsShopNotFound() {
        UUID shopId = UUID.randomUUID();
        when(shopRepository.findByIdAndUserIdAndDeletedAtIsNull(shopId, userId))
                .thenReturn(Mono.empty());

        StepVerifier.create(shopService.disconnectShop(shopId, userId))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.SHOP_NOT_FOUND)
                .verify();
    }

    // ── getShops ──────────────────────────────────────────────────────────────

    @Test
    void getShops_returnsAllActiveShopsForUser() {
        Shop shop = activeShop(UUID.randomUUID(), userId);
        when(shopRepository.findByUserIdAndDeletedAtIsNull(userId))
                .thenReturn(Flux.just(shop));

        StepVerifier.create(shopService.getShops(userId))
                .assertNext(r -> assertThat(r.getPlatform()).isEqualTo("SHOPEE"))
                .verifyComplete();
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private Shop activeShop(UUID id, UUID ownerId) {
        return Shop.builder()
                .id(id)
                .userId(ownerId)
                .platform("SHOPEE")
                .platformShopId("shop-001")
                .shopName("My Shop")
                .accessToken("enc-access")
                .refreshToken("enc-refresh")
                .status("ACTIVE")
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();
    }
}
