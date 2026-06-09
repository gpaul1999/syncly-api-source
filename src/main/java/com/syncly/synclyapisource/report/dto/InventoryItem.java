package com.syncly.synclyapisource.report.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.util.UUID;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class InventoryItem {
    private UUID productId;
    private String productName;
    private String internalSku;
    private int quantity;
    private int reservedQuantity;
    private int available;
    private int lowStockThreshold;
    private String stockStatus;    // LOW | OUT_OF_STOCK
}
