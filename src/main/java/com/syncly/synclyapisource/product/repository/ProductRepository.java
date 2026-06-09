package com.syncly.synclyapisource.product.repository;

import com.syncly.synclyapisource.product.entity.Product;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface ProductRepository extends R2dbcRepository<Product, UUID> {

    Flux<Product> findByUserIdAndDeletedAtIsNull(UUID userId);

    Mono<Product> findByIdAndUserIdAndDeletedAtIsNull(UUID id, UUID userId);
}
