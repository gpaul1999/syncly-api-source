package com.syncly.synclyapisource.order.repository;

import com.syncly.synclyapisource.order.entity.Order;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.UUID;

public interface OrderRepository extends R2dbcRepository<Order, UUID> {

    Mono<Order> findByShopIdAndPlatformOrderId(UUID shopId, String platformOrderId);

    Flux<Order> findByShopIdInOrderByCreatedAtDesc(Collection<UUID> shopIds);

    @Query("""
            SELECT o.* FROM orders o
            WHERE o.shop_id = ANY(:shopIds)
              AND o.status = :status
            ORDER BY o.created_at DESC
            LIMIT :limit
            """)
    Flux<Order> findByShopIdInAndStatusOrderByCreatedAt(UUID[] shopIds, String status, int limit);

    @Query("""
            SELECT o.* FROM orders o
            WHERE o.shop_id = ANY(:shopIds)
              AND o.created_at >= :from
              AND o.created_at <= :to
            ORDER BY o.created_at DESC
            LIMIT :limit
            """)
    Flux<Order> findByShopIdInAndDateRangeOrderByCreatedAt(
            UUID[] shopIds, OffsetDateTime from, OffsetDateTime to, int limit);

    @Query("""
            SELECT o.* FROM orders o
            WHERE o.shop_id = ANY(:shopIds)
              AND o.status = :status
              AND o.created_at >= :from
              AND o.created_at <= :to
            ORDER BY o.created_at DESC
            LIMIT :limit
            """)
    Flux<Order> findByShopIdInAndStatusAndDateRangeOrderByCreatedAt(
            UUID[] shopIds, String status, OffsetDateTime from, OffsetDateTime to, int limit);
}
