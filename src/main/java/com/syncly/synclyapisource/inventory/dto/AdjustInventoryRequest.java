package com.syncly.synclyapisource.inventory.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AdjustInventoryRequest {

    @NotNull
    private Integer delta;   // positive = restock, negative = manual deduction

    private String note;
}
