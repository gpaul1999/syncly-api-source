package com.syncly.synclyapisource.inventory.repository;

import com.syncly.synclyapisource.inventory.entity.InventoryLog;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Flux;

import java.util.UUID;

public interface InventoryLogRepository extends R2dbcRepository<InventoryLog, UUID> {

    Flux<InventoryLog> findByProductIdOrderByCreatedAtDesc(UUID productId);
}
