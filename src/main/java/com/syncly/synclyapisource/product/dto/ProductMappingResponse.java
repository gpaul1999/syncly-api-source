package com.syncly.synclyapisource.product.dto;

import com.syncly.synclyapisource.product.entity.ProductMapping;
import lombok.Builder;
import lombok.Data;

import java.time.OffsetDateTime;
import java.util.UUID;

@Data
@Builder
public class ProductMappingResponse {
    private UUID id;
    private UUID productId;
    private UUID shopId;
    private String platformItemId;
    private String platformSku;
    private OffsetDateTime createdAt;

    public static ProductMappingResponse from(ProductMapping m) {
        return ProductMappingResponse.builder()
                .id(m.getId())
                .productId(m.getProductId())
                .shopId(m.getShopId())
                .platformItemId(m.getPlatformItemId())
                .platformSku(m.getPlatformSku())
                .createdAt(m.getCreatedAt())
                .build();
    }
}
