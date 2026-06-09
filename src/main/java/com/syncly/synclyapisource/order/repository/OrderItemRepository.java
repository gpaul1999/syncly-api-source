package com.syncly.synclyapisource.order.repository;

import com.syncly.synclyapisource.order.entity.OrderItem;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Flux;

import java.util.Collection;
import java.util.UUID;

public interface OrderItemRepository extends R2dbcRepository<OrderItem, UUID> {

    Flux<OrderItem> findByOrderId(UUID orderId);

    Flux<OrderItem> findByOrderIdIn(Collection<UUID> orderIds);
}
