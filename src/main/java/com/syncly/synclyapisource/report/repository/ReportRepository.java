package com.syncly.synclyapisource.report.repository;

import com.syncly.synclyapisource.report.dto.InventoryItem;
import com.syncly.synclyapisource.report.dto.RevenueDataPoint;
import com.syncly.synclyapisource.report.dto.TopProductItem;
import lombok.RequiredArgsConstructor;
import org.springframework.r2dbc.core.DatabaseClient;
import org.springframework.stereotype.Repository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;

@Repository
@RequiredArgsConstructor
public class ReportRepository {

    private final DatabaseClient db;

    // ── Revenue ───────────────────────────────────────────────────────────────

    public Mono<BigDecimal> getTotalRevenue(UUID[] shopIds, OffsetDateTime from, OffsetDateTime to) {
        return db.sql("""
                SELECT COALESCE(SUM(total_amount), 0) AS revenue
                FROM orders
                WHERE shop_id = ANY(:shopIds)
                  AND created_at >= :from
                  AND created_at <= :to
                  AND status NOT IN ('CANCELLED', 'RETURNING', 'RETURNED')
                """)
                .bind("shopIds", shopIds)
                .bind("from", from)
                .bind("to", to)
                .map((row, meta) -> row.get("revenue", BigDecimal.class))
                .one()
                .defaultIfEmpty(BigDecimal.ZERO);
    }

    public Flux<RevenueDataPoint> getRevenueSeries(UUID[] shopIds, OffsetDateTime from,
                                                    OffsetDateTime to, String truncUnit) {
        // truncUnit is enum-derived ("day"|"week"|"month") — safe to embed
        String sql = """
                SELECT date_trunc('""" + truncUnit + """
', created_at) AS period,
                       COALESCE(SUM(total_amount), 0) AS revenue,
                       COUNT(id) AS order_count
                FROM orders
                WHERE shop_id = ANY(:shopIds)
                  AND created_at >= :from
                  AND created_at <= :to
                  AND status NOT IN ('CANCELLED', 'RETURNING', 'RETURNED')
                GROUP BY period
                ORDER BY period
                """;
        return db.sql(sql)
                .bind("shopIds", shopIds)
                .bind("from", from)
                .bind("to", to)
                .map((row, meta) -> RevenueDataPoint.builder()
                        .period(row.get("period", OffsetDateTime.class))
                        .revenue(row.get("revenue", BigDecimal.class))
                        .orderCount(row.get("order_count", Long.class))
                        .build())
                .all();
    }

    // ── Order counts ──────────────────────────────────────────────────────────

    public Mono<Long> getOrderCount(UUID[] shopIds, OffsetDateTime from, OffsetDateTime to) {
        return db.sql("""
                SELECT COUNT(id) AS cnt
                FROM orders
                WHERE shop_id = ANY(:shopIds)
                  AND created_at >= :from
                  AND created_at <= :to
                """)
                .bind("shopIds", shopIds)
                .bind("from", from)
                .bind("to", to)
                .map((row, meta) -> row.get("cnt", Long.class))
                .one()
                .defaultIfEmpty(0L);
    }

    public Mono<Map<String, Long>> getOrderCountByStatus(UUID[] shopIds,
                                                          OffsetDateTime from, OffsetDateTime to) {
        return db.sql("""
                SELECT status, COUNT(id) AS cnt
                FROM orders
                WHERE shop_id = ANY(:shopIds)
                  AND created_at >= :from
                  AND created_at <= :to
                GROUP BY status
                """)
                .bind("shopIds", shopIds)
                .bind("from", from)
                .bind("to", to)
                .map((row, meta) -> Map.entry(
                        row.get("status", String.class),
                        row.get("cnt", Long.class)))
                .all()
                .collectMap(Map.Entry::getKey, Map.Entry::getValue);
    }

    public Mono<Map<String, Long>> getOrderCountByPlatform(UUID[] shopIds,
                                                            OffsetDateTime from, OffsetDateTime to) {
        return db.sql("""
                SELECT s.platform, COUNT(o.id) AS cnt
                FROM orders o
                JOIN shops s ON o.shop_id = s.id
                WHERE o.shop_id = ANY(:shopIds)
                  AND o.created_at >= :from
                  AND o.created_at <= :to
                GROUP BY s.platform
                """)
                .bind("shopIds", shopIds)
                .bind("from", from)
                .bind("to", to)
                .map((row, meta) -> Map.entry(
                        row.get("platform", String.class),
                        row.get("cnt", Long.class)))
                .all()
                .collectMap(Map.Entry::getKey, Map.Entry::getValue);
    }

    // ── Top products ──────────────────────────────────────────────────────────

    public Flux<TopProductItem> getTopProducts(UUID[] shopIds, OffsetDateTime from,
                                                OffsetDateTime to, int limit) {
        return db.sql("""
                SELECT oi.platform_sku,
                       oi.product_name,
                       SUM(oi.quantity)   AS total_quantity,
                       SUM(oi.total_price) AS total_revenue
                FROM order_items oi
                JOIN orders o ON oi.order_id = o.id
                WHERE o.shop_id = ANY(:shopIds)
                  AND o.created_at >= :from
                  AND o.created_at <= :to
                  AND o.status NOT IN ('CANCELLED', 'RETURNING', 'RETURNED')
                GROUP BY oi.platform_sku, oi.product_name
                ORDER BY total_revenue DESC
                LIMIT :limit
                """)
                .bind("shopIds", shopIds)
                .bind("from", from)
                .bind("to", to)
                .bind("limit", limit)
                .map((row, meta) -> TopProductItem.builder()
                        .platformSku(row.get("platform_sku", String.class))
                        .productName(row.get("product_name", String.class))
                        .totalQuantity(row.get("total_quantity", Long.class))
                        .totalRevenue(row.get("total_revenue", BigDecimal.class))
                        .build())
                .all();
    }

    // ── Inventory ─────────────────────────────────────────────────────────────

    public Mono<long[]> getInventoryCounts(UUID userId) {
        return db.sql("""
                SELECT
                    COUNT(*)                                                              AS total,
                    COUNT(CASE WHEN (i.quantity - i.reserved_quantity) > 0
                                AND (i.quantity - i.reserved_quantity) <= i.low_stock_threshold
                               THEN 1 END)                                                AS low_stock,
                    COUNT(CASE WHEN (i.quantity - i.reserved_quantity) <= 0 THEN 1 END)  AS out_of_stock
                FROM inventory i
                JOIN products p ON i.product_id = p.id
                WHERE p.user_id = :userId AND p.deleted_at IS NULL
                """)
                .bind("userId", userId)
                .map((row, meta) -> new long[]{
                        row.get("total", Long.class),
                        row.get("low_stock", Long.class),
                        row.get("out_of_stock", Long.class)
                })
                .one()
                .defaultIfEmpty(new long[]{0L, 0L, 0L});
    }

    public Flux<InventoryItem> getInventoryAlertItems(UUID userId, int limit) {
        return db.sql("""
                SELECT p.id                             AS product_id,
                       p.name                           AS product_name,
                       p.internal_sku,
                       i.quantity,
                       i.reserved_quantity,
                       i.low_stock_threshold,
                       (i.quantity - i.reserved_quantity) AS available
                FROM inventory i
                JOIN products p ON i.product_id = p.id
                WHERE p.user_id = :userId
                  AND p.deleted_at IS NULL
                  AND (i.quantity - i.reserved_quantity) <= i.low_stock_threshold
                ORDER BY (i.quantity - i.reserved_quantity) ASC
                LIMIT :limit
                """)
                .bind("userId", userId)
                .bind("limit", limit)
                .map((row, meta) -> {
                    int available = row.get("available", Integer.class);
                    return InventoryItem.builder()
                            .productId(row.get("product_id", UUID.class))
                            .productName(row.get("product_name", String.class))
                            .internalSku(row.get("internal_sku", String.class))
                            .quantity(row.get("quantity", Integer.class))
                            .reservedQuantity(row.get("reserved_quantity", Integer.class))
                            .available(available)
                            .lowStockThreshold(row.get("low_stock_threshold", Integer.class))
                            .stockStatus(available <= 0 ? "OUT_OF_STOCK" : "LOW")
                            .build();
                })
                .all();
    }
}
