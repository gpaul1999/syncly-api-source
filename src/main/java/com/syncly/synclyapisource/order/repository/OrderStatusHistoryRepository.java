package com.syncly.synclyapisource.order.repository;

import com.syncly.synclyapisource.order.entity.OrderStatusHistory;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Flux;

import java.util.UUID;

public interface OrderStatusHistoryRepository extends R2dbcRepository<OrderStatusHistory, UUID> {

    Flux<OrderStatusHistory> findByOrderIdOrderByCreatedAtAsc(UUID orderId);
}
