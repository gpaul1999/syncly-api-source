package com.syncly.synclyapisource.report.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.Map;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DashboardResponse {
    private BigDecimal revenueToday;
    private BigDecimal revenueThisWeek;
    private BigDecimal revenueThisMonth;
    private long ordersToday;
    private long ordersThisWeek;
    private long ordersThisMonth;
    private Map<String, Long> ordersByStatus;
    private Map<String, Long> ordersByPlatform;
    private long lowStockCount;
    private long outOfStockCount;
}
