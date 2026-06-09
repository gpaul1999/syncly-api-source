package com.syncly.synclyapisource.order.service;

import com.syncly.synclyapisource.order.dto.OrderListFilter;
import com.syncly.synclyapisource.order.dto.OrderResponse;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface OrderQueryService {

    /** Lists orders belonging to the given user's shops, with optional filters. */
    Flux<OrderResponse> getOrders(UUID userId, OrderListFilter filter);

    /** Returns a single order (with items) if it belongs to the user. */
    Mono<OrderResponse> getOrder(UUID orderId, UUID userId);
}
