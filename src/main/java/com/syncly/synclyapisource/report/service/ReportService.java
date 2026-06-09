package com.syncly.synclyapisource.report.service;

import com.syncly.synclyapisource.report.dto.*;
import com.syncly.synclyapisource.report.enums.ReportGroupBy;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;
import java.util.UUID;

public interface ReportService {

    Mono<RevenueReportResponse> getRevenueReport(UUID userId, OffsetDateTime from,
                                                  OffsetDateTime to, ReportGroupBy groupBy);

    Mono<OrderStatsResponse> getOrderStats(UUID userId, OffsetDateTime from, OffsetDateTime to);

    Flux<TopProductItem> getTopProducts(UUID userId, OffsetDateTime from,
                                        OffsetDateTime to, int limit);

    Mono<InventoryOverviewResponse> getInventoryOverview(UUID userId, int limit);

    Mono<DashboardResponse> getDashboard(UUID userId);
}
