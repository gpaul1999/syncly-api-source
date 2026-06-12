package com.syncly.synclyapisource.order.dto;

import com.syncly.synclyapisource.common.response.MetaData;
import lombok.Value;

import java.util.List;

@Value
public class OrderPage {
    List<OrderResponse> items;
    MetaData meta;
}
