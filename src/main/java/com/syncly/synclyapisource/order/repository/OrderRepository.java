package com.syncly.synclyapisource.order.repository;

import com.syncly.synclyapisource.order.entity.Order;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;
import java.util.UUID;

public interface OrderRepository extends R2dbcRepository<Order, UUID> {

    Mono<Order> findByShopIdAndPlatformOrderId(UUID shopId, String platformOrderId);

    // ── No filter ─────────────────────────────────────────────────────────────

    @Query("""
            SELECT * FROM orders
            WHERE shop_id = ANY(:shopIds)
            ORDER BY created_at DESC, id DESC
            LIMIT :limit
            """)
    Flux<Order> findFirstPage(UUID[] shopIds, int limit);

    @Query("""
            SELECT * FROM orders
            WHERE shop_id = ANY(:shopIds)
              AND (created_at < :cursorCreatedAt
                   OR (created_at = :cursorCreatedAt AND id < :cursorId))
            ORDER BY created_at DESC, id DESC
            LIMIT :limit
            """)
    Flux<Order> findPageAfterCursor(UUID[] shopIds, OffsetDateTime cursorCreatedAt, UUID cursorId, int limit);

    // ── Status only ───────────────────────────────────────────────────────────

    @Query("""
            SELECT * FROM orders
            WHERE shop_id = ANY(:shopIds)
              AND status = :status
            ORDER BY created_at DESC, id DESC
            LIMIT :limit
            """)
    Flux<Order> findFirstPageByStatus(UUID[] shopIds, String status, int limit);

    @Query("""
            SELECT * FROM orders
            WHERE shop_id = ANY(:shopIds)
              AND status = :status
              AND (created_at < :cursorCreatedAt
                   OR (created_at = :cursorCreatedAt AND id < :cursorId))
            ORDER BY created_at DESC, id DESC
            LIMIT :limit
            """)
    Flux<Order> findPageByStatusAfterCursor(
            UUID[] shopIds, String status,
            OffsetDateTime cursorCreatedAt, UUID cursorId, int limit);

    // ── Date range only ───────────────────────────────────────────────────────

    @Query("""
            SELECT * FROM orders
            WHERE shop_id = ANY(:shopIds)
              AND created_at >= :from AND created_at <= :to
            ORDER BY created_at DESC, id DESC
            LIMIT :limit
            """)
    Flux<Order> findFirstPageByDateRange(UUID[] shopIds, OffsetDateTime from, OffsetDateTime to, int limit);

    @Query("""
            SELECT * FROM orders
            WHERE shop_id = ANY(:shopIds)
              AND created_at >= :from AND created_at <= :to
              AND (created_at < :cursorCreatedAt
                   OR (created_at = :cursorCreatedAt AND id < :cursorId))
            ORDER BY created_at DESC, id DESC
            LIMIT :limit
            """)
    Flux<Order> findPageByDateRangeAfterCursor(
            UUID[] shopIds, OffsetDateTime from, OffsetDateTime to,
            OffsetDateTime cursorCreatedAt, UUID cursorId, int limit);

    // ── Status + date range ───────────────────────────────────────────────────

    @Query("""
            SELECT * FROM orders
            WHERE shop_id = ANY(:shopIds)
              AND status = :status
              AND created_at >= :from AND created_at <= :to
            ORDER BY created_at DESC, id DESC
            LIMIT :limit
            """)
    Flux<Order> findFirstPageByStatusAndDateRange(
            UUID[] shopIds, String status, OffsetDateTime from, OffsetDateTime to, int limit);

    @Query("""
            SELECT * FROM orders
            WHERE shop_id = ANY(:shopIds)
              AND status = :status
              AND created_at >= :from AND created_at <= :to
              AND (created_at < :cursorCreatedAt
                   OR (created_at = :cursorCreatedAt AND id < :cursorId))
            ORDER BY created_at DESC, id DESC
            LIMIT :limit
            """)
    Flux<Order> findPageByStatusAndDateRangeAfterCursor(
            UUID[] shopIds, String status, OffsetDateTime from, OffsetDateTime to,
            OffsetDateTime cursorCreatedAt, UUID cursorId, int limit);
}
