package com.syncly.synclyapisource.product.dto;

import com.syncly.synclyapisource.inventory.dto.InventoryResponse;
import com.syncly.synclyapisource.product.entity.Product;
import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
public class ProductResponse {
    private UUID id;
    private String name;
    private String internalSku;
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
    private InventoryResponse inventory;   // null if not yet initialized

    public static ProductResponse from(Product p, InventoryResponse inventory) {
        return ProductResponse.builder()
                .id(p.getId())
                .name(p.getName())
                .internalSku(p.getInternalSku())
                .createdAt(p.getCreatedAt())
                .updatedAt(p.getUpdatedAt())
                .inventory(inventory)
                .build();
    }
}
