package com.syncly.synclyapisource.product.dto;

import lombok.Data;

@Data
public class ProductListFilter {

    private int limit = 20;
    private String cursor;

    public int getSafeLimit() {
        return Math.min(Math.max(limit, 1), 100);
    }
}
