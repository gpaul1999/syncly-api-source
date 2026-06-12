package com.syncly.synclyapisource.order.service;

import com.syncly.synclyapisource.order.dto.OrderListFilter;
import com.syncly.synclyapisource.order.dto.OrderPage;
import com.syncly.synclyapisource.order.dto.OrderResponse;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface OrderQueryService {

    Mono<OrderPage> getOrders(UUID userId, OrderListFilter filter);

    Mono<OrderResponse> getOrder(UUID orderId, UUID userId);
}
