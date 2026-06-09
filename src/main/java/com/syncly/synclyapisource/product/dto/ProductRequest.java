package com.syncly.synclyapisource.product.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ProductRequest {

    @NotBlank
    @Size(max = 255)
    private String name;

    @Size(max = 255)
    private String internalSku;
}
