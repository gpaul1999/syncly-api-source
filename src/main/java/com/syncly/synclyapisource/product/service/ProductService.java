package com.syncly.synclyapisource.product.service;

import com.syncly.synclyapisource.product.dto.*;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface ProductService {

    Mono<ProductPage> getProducts(UUID userId, ProductListFilter filter);

    Mono<ProductResponse> getProduct(UUID productId, UUID userId);

    Mono<ProductResponse> createProduct(UUID userId, ProductRequest request);

    Mono<ProductResponse> updateProduct(UUID productId, UUID userId, ProductRequest request);

    Mono<Void> deleteProduct(UUID productId, UUID userId);

    // ── Mappings ──────────────────────────────────────────────────────────────

    Flux<ProductMappingResponse> getMappings(UUID productId, UUID userId);

    Mono<ProductMappingResponse> addMapping(UUID productId, UUID userId, ProductMappingRequest request);

    Mono<Void> removeMapping(UUID mappingId, UUID productId, UUID userId);
}
