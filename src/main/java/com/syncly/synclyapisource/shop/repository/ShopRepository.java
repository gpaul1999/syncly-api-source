package com.syncly.synclyapisource.shop.repository;

import com.syncly.synclyapisource.shop.entity.Shop;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;
import java.util.UUID;

public interface ShopRepository extends R2dbcRepository<Shop, UUID> {

    Flux<Shop> findByUserIdAndDeletedAtIsNull(UUID userId);

    Mono<Shop> findByIdAndUserIdAndDeletedAtIsNull(UUID id, UUID userId);

    Mono<Shop> findByUserIdAndPlatformAndPlatformShopIdAndDeletedAtIsNull(
            UUID userId, String platform, String platformShopId);

    /** Used by the token-refresh scheduler to find shops whose tokens are about to expire. */
    Flux<Shop> findByStatusAndTokenExpiresAtBefore(String status, OffsetDateTime threshold);

    /** Used by the order-sync scheduler to iterate all connected shops. */
    Flux<Shop> findByStatusAndDeletedAtIsNull(String status);
}
