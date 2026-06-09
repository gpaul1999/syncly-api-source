package com.syncly.synclyapisource.report.controller;

import com.syncly.synclyapisource.common.response.ApiResponse;
import com.syncly.synclyapisource.report.dto.*;
import com.syncly.synclyapisource.report.enums.ReportGroupBy;
import com.syncly.synclyapisource.report.service.ReportService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService reportService;

    @GetMapping("/dashboard")
    public Mono<ResponseEntity<ApiResponse<DashboardResponse>>> dashboard(Authentication auth) {
        return reportService.getDashboard(userId(auth))
                .map(d -> ResponseEntity.ok(ApiResponse.success(d)));
    }

    @GetMapping("/revenue")
    public Mono<ResponseEntity<ApiResponse<RevenueReportResponse>>> revenue(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
            @RequestParam(defaultValue = "DAY") ReportGroupBy groupBy,
            Authentication auth) {

        OffsetDateTime resolvedTo = to != null ? to : OffsetDateTime.now();
        OffsetDateTime resolvedFrom = from != null ? from : resolvedTo.minusDays(30);

        return reportService.getRevenueReport(userId(auth), resolvedFrom, resolvedTo, groupBy)
                .map(r -> ResponseEntity.ok(ApiResponse.success(r)));
    }

    @GetMapping("/orders")
    public Mono<ResponseEntity<ApiResponse<OrderStatsResponse>>> orders(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
            Authentication auth) {

        OffsetDateTime resolvedTo = to != null ? to : OffsetDateTime.now();
        OffsetDateTime resolvedFrom = from != null ? from : resolvedTo.minusDays(30);

        return reportService.getOrderStats(userId(auth), resolvedFrom, resolvedTo)
                .map(s -> ResponseEntity.ok(ApiResponse.success(s)));
    }

    @GetMapping("/top-products")
    public Mono<ResponseEntity<ApiResponse<List<TopProductItem>>>> topProducts(
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime from,
            @RequestParam(required = false)
            @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) OffsetDateTime to,
            @RequestParam(defaultValue = "10") int limit,
            Authentication auth) {

        OffsetDateTime resolvedTo = to != null ? to : OffsetDateTime.now();
        OffsetDateTime resolvedFrom = from != null ? from : resolvedTo.minusDays(30);
        int safeLimit = Math.min(limit, 100);

        return reportService.getTopProducts(userId(auth), resolvedFrom, resolvedTo, safeLimit)
                .collectList()
                .map(list -> ResponseEntity.ok(ApiResponse.success(list)));
    }

    @GetMapping("/inventory")
    public Mono<ResponseEntity<ApiResponse<InventoryOverviewResponse>>> inventory(
            @RequestParam(defaultValue = "50") int limit,
            Authentication auth) {

        return reportService.getInventoryOverview(userId(auth), Math.min(limit, 200))
                .map(inv -> ResponseEntity.ok(ApiResponse.success(inv)));
    }

    private UUID userId(Authentication auth) {
        return UUID.fromString(auth.getName());
    }
}
