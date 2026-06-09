package com.syncly.synclyapisource.report.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RevenueReportResponse {
    private List<RevenueDataPoint> series;
    private BigDecimal totalRevenue;
    private long totalOrders;
}
