package com.syncly.synclyapisource.report.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.math.BigDecimal;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TopProductItem {
    private String platformSku;
    private String productName;
    private long totalQuantity;
    private BigDecimal totalRevenue;
}
