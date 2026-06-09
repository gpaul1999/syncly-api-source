package com.syncly.synclyapisource.product.repository;

import com.syncly.synclyapisource.product.entity.ProductMapping;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface ProductMappingRepository extends R2dbcRepository<ProductMapping, UUID> {

    Flux<ProductMapping> findByProductId(UUID productId);

    Mono<ProductMapping> findByShopIdAndPlatformSku(UUID shopId, String platformSku);

    Mono<ProductMapping> findByProductIdAndShopId(UUID productId, UUID shopId);

    Mono<Void> deleteByProductId(UUID productId);
}
