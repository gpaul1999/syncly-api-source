package com.syncly.synclyapisource.product.dto;

import com.syncly.synclyapisource.common.response.MetaData;
import lombok.Value;

import java.util.List;

@Value
public class ProductPage {
    List<ProductResponse> items;
    MetaData meta;
}
