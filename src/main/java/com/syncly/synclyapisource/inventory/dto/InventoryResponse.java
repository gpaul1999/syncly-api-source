package com.syncly.synclyapisource.inventory.dto;

import com.syncly.synclyapisource.inventory.entity.Inventory;
import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
public class InventoryResponse {
    private UUID id;
    private UUID productId;
    private int quantity;
    private int reservedQuantity;
    private int availableQuantity;
    private int lowStockThreshold;
    private boolean lowStock;
    private OffsetDateTime updatedAt;

    public static InventoryResponse from(Inventory inv) {
        int available = inv.getQuantity() - inv.getReservedQuantity();
        return InventoryResponse.builder()
                .id(inv.getId())
                .productId(inv.getProductId())
                .quantity(inv.getQuantity())
                .reservedQuantity(inv.getReservedQuantity())
                .availableQuantity(available)
                .lowStockThreshold(inv.getLowStockThreshold())
                .lowStock(available <= inv.getLowStockThreshold())
                .updatedAt(inv.getUpdatedAt())
                .build();
    }
}
