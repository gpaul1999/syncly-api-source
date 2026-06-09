package com.syncly.synclyapisource.inventory.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SetInventoryRequest {

    @NotNull
    @Min(0)
    private Integer quantity;

    @Min(0)
    private Integer lowStockThreshold = 5;
}
