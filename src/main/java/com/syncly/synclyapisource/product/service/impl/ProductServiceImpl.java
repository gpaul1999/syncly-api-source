package com.syncly.synclyapisource.product.service.impl;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.inventory.repository.InventoryRepository;
import com.syncly.synclyapisource.inventory.dto.InventoryResponse;
import com.syncly.synclyapisource.product.dto.*;
import com.syncly.synclyapisource.product.entity.Product;
import com.syncly.synclyapisource.product.entity.ProductMapping;
import com.syncly.synclyapisource.product.repository.ProductMappingRepository;
import com.syncly.synclyapisource.product.repository.ProductRepository;
import com.syncly.synclyapisource.product.service.ProductService;
import com.syncly.synclyapisource.shop.repository.ShopRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ProductServiceImpl implements ProductService {

    private final ProductRepository productRepository;
    private final ProductMappingRepository mappingRepository;
    private final InventoryRepository inventoryRepository;
    private final ShopRepository shopRepository;

    @Override
    public Flux<ProductResponse> getProducts(UUID userId) {
        return productRepository.findByUserIdAndDeletedAtIsNull(userId)
                .flatMap(product ->
                        inventoryRepository.findByProductId(product.getId())
                                .map(InventoryResponse::from)
                                .map(inv -> ProductResponse.from(product, inv))
                                .defaultIfEmpty(ProductResponse.from(product, null)));
    }

    @Override
    public Mono<ProductResponse> getProduct(UUID productId, UUID userId) {
        return productRepository.findByIdAndUserIdAndDeletedAtIsNull(productId, userId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.PRODUCT_NOT_FOUND,
                        "Product not found: " + productId)))
                .flatMap(product ->
                        inventoryRepository.findByProductId(product.getId())
                                .map(InventoryResponse::from)
                                .map(inv -> ProductResponse.from(product, inv))
                                .defaultIfEmpty(ProductResponse.from(product, null)));
    }

    @Override
    public Mono<ProductResponse> createProduct(UUID userId, ProductRequest request) {
        Product product = Product.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .name(request.getName())
                .internalSku(request.getInternalSku())
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();

        return productRepository.save(product)
                .map(saved -> ProductResponse.from(saved, null));
    }

    @Override
    public Mono<ProductResponse> updateProduct(UUID productId, UUID userId, ProductRequest request) {
        return productRepository.findByIdAndUserIdAndDeletedAtIsNull(productId, userId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.PRODUCT_NOT_FOUND,
                        "Product not found: " + productId)))
                .flatMap(product -> {
                    product.setName(request.getName());
                    product.setInternalSku(request.getInternalSku());
                    product.setUpdatedAt(OffsetDateTime.now());
                    return productRepository.save(product);
                })
                .flatMap(product ->
                        inventoryRepository.findByProductId(product.getId())
                                .map(InventoryResponse::from)
                                .map(inv -> ProductResponse.from(product, inv))
                                .defaultIfEmpty(ProductResponse.from(product, null)));
    }

    @Override
    public Mono<Void> deleteProduct(UUID productId, UUID userId) {
        return productRepository.findByIdAndUserIdAndDeletedAtIsNull(productId, userId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.PRODUCT_NOT_FOUND,
                        "Product not found: " + productId)))
                .flatMap(product -> {
                    product.setDeletedAt(OffsetDateTime.now());
                    product.setUpdatedAt(OffsetDateTime.now());
                    return productRepository.save(product);
                })
                .then();
    }

    // ── Mappings ──────────────────────────────────────────────────────────────

    @Override
    public Flux<ProductMappingResponse> getMappings(UUID productId, UUID userId) {
        return verifyOwnership(productId, userId)
                .thenMany(mappingRepository.findByProductId(productId))
                .map(ProductMappingResponse::from);
    }

    @Override
    public Mono<ProductMappingResponse> addMapping(UUID productId, UUID userId,
                                                    ProductMappingRequest request) {
        return verifyOwnership(productId, userId)
                .then(verifyShopOwnership(request.getShopId(), userId))
                .then(Mono.defer(() -> {
                    ProductMapping mapping = ProductMapping.builder()
                            .id(UUID.randomUUID())
                            .productId(productId)
                            .shopId(request.getShopId())
                            .platformItemId(request.getPlatformItemId())
                            .platformSku(request.getPlatformSku())
                            .createdAt(OffsetDateTime.now())
                            .updatedAt(OffsetDateTime.now())
                            .build();
                    return mappingRepository.save(mapping);
                }))
                .map(ProductMappingResponse::from);
    }

    @Override
    public Mono<Void> removeMapping(UUID mappingId, UUID productId, UUID userId) {
        return verifyOwnership(productId, userId)
                .then(mappingRepository.findById(mappingId))
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.RESOURCE_NOT_FOUND,
                        "Mapping not found: " + mappingId)))
                .flatMap(mapping -> {
                    if (!mapping.getProductId().equals(productId)) {
                        return Mono.error(new AppException(ErrorCode.FORBIDDEN, "Access denied"));
                    }
                    return mappingRepository.delete(mapping);
                });
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Mono<Product> verifyOwnership(UUID productId, UUID userId) {
        return productRepository.findByIdAndUserIdAndDeletedAtIsNull(productId, userId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.PRODUCT_NOT_FOUND,
                        "Product not found: " + productId)));
    }

    private Mono<Void> verifyShopOwnership(UUID shopId, UUID userId) {
        return shopRepository.findByIdAndUserIdAndDeletedAtIsNull(shopId, userId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.SHOP_NOT_FOUND,
                        "Shop not found or not yours: " + shopId)))
                .then();
    }
}
