package com.syncly.synclyapisource.product.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.relational.core.mapping.Table;

import java.time.OffsetDateTime;
import java.util.UUID;

@Table("product_mappings")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductMapping {

    @Id
    private UUID id;

    private UUID productId;
    private UUID shopId;
    private String platformItemId;  // platform's item/listing ID
    private String platformSku;     // platform's variant SKU
    private OffsetDateTime createdAt;
    private OffsetDateTime updatedAt;
}
