package com.syncly.synclyapisource.product.repository;

import com.syncly.synclyapisource.product.entity.Product;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;
import java.util.UUID;

public interface ProductRepository extends R2dbcRepository<Product, UUID> {

    Mono<Product> findByIdAndUserIdAndDeletedAtIsNull(UUID id, UUID userId);

    @Query("""
            SELECT * FROM products
            WHERE user_id = :userId AND deleted_at IS NULL
            ORDER BY created_at DESC, id DESC
            LIMIT :limit
            """)
    Flux<Product> findPageByUserId(UUID userId, int limit);

    @Query("""
            SELECT * FROM products
            WHERE user_id = :userId AND deleted_at IS NULL
              AND (created_at < :cursorCreatedAt
                   OR (created_at = :cursorCreatedAt AND id < :cursorId))
            ORDER BY created_at DESC, id DESC
            LIMIT :limit
            """)
    Flux<Product> findPageByUserIdAfterCursor(
            UUID userId, OffsetDateTime cursorCreatedAt, UUID cursorId, int limit);
}
