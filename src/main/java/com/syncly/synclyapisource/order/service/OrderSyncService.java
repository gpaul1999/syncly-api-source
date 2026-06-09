package com.syncly.synclyapisource.order.service;

import com.syncly.synclyapisource.order.entity.Order;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;
import java.util.UUID;

public interface OrderSyncService {

    /**
     * Syncs a single order from the platform into local DB.
     * Creates the order if it does not exist; updates status + history if it does.
     */
    Mono<Order> syncOrder(UUID shopId, String platformOrderId);

    /**
     * Syncs all orders for the given shop within [from, to].
     * Handles platform pagination internally.
     */
    Mono<Void> syncOrdersInRange(UUID shopId, OffsetDateTime from, OffsetDateTime to);
}
