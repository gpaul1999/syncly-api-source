package com.syncly.synclyapisource.report.service.impl;

import com.syncly.synclyapisource.report.dto.*;
import com.syncly.synclyapisource.report.enums.ReportGroupBy;
import com.syncly.synclyapisource.report.repository.ReportRepository;
import com.syncly.synclyapisource.report.service.ReportService;
import com.syncly.synclyapisource.shop.entity.Shop;
import com.syncly.synclyapisource.shop.repository.ShopRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

    private final ReportRepository reportRepository;
    private final ShopRepository shopRepository;

    @Override
    public Mono<RevenueReportResponse> getRevenueReport(UUID userId, OffsetDateTime from,
                                                         OffsetDateTime to, ReportGroupBy groupBy) {
        return resolveShopIds(userId)
                .flatMap(shopIds -> {
                    if (shopIds.length == 0) return Mono.just(emptyRevenueReport());

                    Mono<List<RevenueDataPoint>> series = reportRepository
                            .getRevenueSeries(shopIds, from, to, groupBy.toTruncUnit())
                            .collectList();

                    Mono<BigDecimal> total = reportRepository.getTotalRevenue(shopIds, from, to);
                    Mono<Long> orderCount = reportRepository.getOrderCount(shopIds, from, to);

                    return Mono.zip(series, total, orderCount)
                            .map(t -> RevenueReportResponse.builder()
                                    .series(t.getT1())
                                    .totalRevenue(t.getT2())
                                    .totalOrders(t.getT3())
                                    .build());
                });
    }

    @Override
    public Mono<OrderStatsResponse> getOrderStats(UUID userId, OffsetDateTime from,
                                                   OffsetDateTime to) {
        return resolveShopIds(userId)
                .flatMap(shopIds -> {
                    if (shopIds.length == 0) return Mono.just(emptyOrderStats());

                    Mono<Long> total = reportRepository.getOrderCount(shopIds, from, to);
                    Mono<BigDecimal> revenue = reportRepository.getTotalRevenue(shopIds, from, to);
                    Mono<Map<String, Long>> byStatus = reportRepository
                            .getOrderCountByStatus(shopIds, from, to);
                    Mono<Map<String, Long>> byPlatform = reportRepository
                            .getOrderCountByPlatform(shopIds, from, to);

                    return Mono.zip(total, revenue, byStatus, byPlatform)
                            .map(t -> OrderStatsResponse.builder()
                                    .total(t.getT1())
                                    .totalRevenue(t.getT2())
                                    .byStatus(t.getT3())
                                    .byPlatform(t.getT4())
                                    .build());
                });
    }

    @Override
    public Flux<TopProductItem> getTopProducts(UUID userId, OffsetDateTime from,
                                                OffsetDateTime to, int limit) {
        return resolveShopIds(userId)
                .flatMapMany(shopIds -> {
                    if (shopIds.length == 0) return Flux.empty();
                    return reportRepository.getTopProducts(shopIds, from, to, limit);
                });
    }

    @Override
    public Mono<InventoryOverviewResponse> getInventoryOverview(UUID userId, int limit) {
        Mono<long[]> counts = reportRepository.getInventoryCounts(userId);
        Mono<List<InventoryItem>> items = reportRepository
                .getInventoryAlertItems(userId, limit)
                .collectList();

        return Mono.zip(counts, items)
                .map(t -> {
                    long[] c = t.getT1();
                    return InventoryOverviewResponse.builder()
                            .totalProducts(c[0])
                            .lowStockCount(c[1])
                            .outOfStockCount(c[2])
                            .alertItems(t.getT2())
                            .build();
                });
    }

    @Override
    public Mono<DashboardResponse> getDashboard(UUID userId) {
        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        OffsetDateTime startOfDay = now.truncatedTo(ChronoUnit.DAYS);
        OffsetDateTime startOfWeek = now
                .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                .truncatedTo(ChronoUnit.DAYS);
        OffsetDateTime startOfMonth = now.withDayOfMonth(1).truncatedTo(ChronoUnit.DAYS);

        return resolveShopIds(userId)
                .flatMap(shopIds -> {
                    if (shopIds.length == 0) return Mono.just(emptyDashboard());

                    // Revenue queries
                    Mono<BigDecimal> revToday = reportRepository.getTotalRevenue(shopIds, startOfDay, now);
                    Mono<BigDecimal> revWeek = reportRepository.getTotalRevenue(shopIds, startOfWeek, now);
                    Mono<BigDecimal> revMonth = reportRepository.getTotalRevenue(shopIds, startOfMonth, now);

                    // Order count queries
                    Mono<Long> ordToday = reportRepository.getOrderCount(shopIds, startOfDay, now);
                    Mono<Long> ordWeek = reportRepository.getOrderCount(shopIds, startOfWeek, now);
                    Mono<Long> ordMonth = reportRepository.getOrderCount(shopIds, startOfMonth, now);

                    // Breakdown queries for this month
                    Mono<Map<String, Long>> byStatus = reportRepository
                            .getOrderCountByStatus(shopIds, startOfMonth, now);
                    Mono<Map<String, Long>> byPlatform = reportRepository
                            .getOrderCountByPlatform(shopIds, startOfMonth, now);

                    // Inventory alerts
                    Mono<long[]> invCounts = reportRepository.getInventoryCounts(userId);

                    // Execute revenue + order counts in parallel
                    Mono<Object[]> part1 = Mono.zip(revToday, revWeek, revMonth,
                                    ordToday, ordWeek, ordMonth)
                            .map(t -> new Object[]{
                                    t.getT1(), t.getT2(), t.getT3(),
                                    t.getT4(), t.getT5(), t.getT6()
                            });

                    // Execute breakdowns in parallel
                    Mono<Object[]> part2 = Mono.zip(byStatus, byPlatform, invCounts)
                            .map(t -> new Object[]{t.getT1(), t.getT2(), t.getT3()});

                    return Mono.zip(part1, part2)
                            .map(combined -> {
                                Object[] p1 = combined.getT1();
                                Object[] p2 = combined.getT2();
                                long[] inv = (long[]) p2[2];

                                @SuppressWarnings("unchecked")
                                Map<String, Long> statusMap = (Map<String, Long>) p2[0];
                                @SuppressWarnings("unchecked")
                                Map<String, Long> platformMap = (Map<String, Long>) p2[1];

                                return DashboardResponse.builder()
                                        .revenueToday((BigDecimal) p1[0])
                                        .revenueThisWeek((BigDecimal) p1[1])
                                        .revenueThisMonth((BigDecimal) p1[2])
                                        .ordersToday((Long) p1[3])
                                        .ordersThisWeek((Long) p1[4])
                                        .ordersThisMonth((Long) p1[5])
                                        .ordersByStatus(statusMap)
                                        .ordersByPlatform(platformMap)
                                        .lowStockCount(inv[1])
                                        .outOfStockCount(inv[2])
                                        .build();
                            });
                });
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Mono<UUID[]> resolveShopIds(UUID userId) {
        return shopRepository.findByUserIdAndDeletedAtIsNull(userId)
                .map(Shop::getId)
                .collectList()
                .map(list -> list.toArray(new UUID[0]));
    }

    private RevenueReportResponse emptyRevenueReport() {
        return RevenueReportResponse.builder()
                .series(List.of())
                .totalRevenue(BigDecimal.ZERO)
                .totalOrders(0)
                .build();
    }

    private OrderStatsResponse emptyOrderStats() {
        return OrderStatsResponse.builder()
                .total(0)
                .totalRevenue(BigDecimal.ZERO)
                .byStatus(Map.of())
                .byPlatform(Map.of())
                .build();
    }

    private DashboardResponse emptyDashboard() {
        return DashboardResponse.builder()
                .revenueToday(BigDecimal.ZERO)
                .revenueThisWeek(BigDecimal.ZERO)
                .revenueThisMonth(BigDecimal.ZERO)
                .ordersToday(0L)
                .ordersThisWeek(0L)
                .ordersThisMonth(0L)
                .ordersByStatus(Map.of())
                .ordersByPlatform(Map.of())
                .lowStockCount(0L)
                .outOfStockCount(0L)
                .build();
    }
}
