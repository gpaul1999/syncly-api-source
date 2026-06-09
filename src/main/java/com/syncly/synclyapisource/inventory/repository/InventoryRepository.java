package com.syncly.synclyapisource.inventory.repository;

import com.syncly.synclyapisource.inventory.entity.Inventory;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.r2dbc.repository.R2dbcRepository;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface InventoryRepository extends R2dbcRepository<Inventory, UUID> {

    Mono<Inventory> findByProductId(UUID productId);

    /**
     * Acquires a row-level lock via FOR UPDATE.
     * Must be called within an active @Transactional context.
     */
    @Query("SELECT * FROM inventory WHERE product_id = :productId FOR UPDATE")
    Mono<Inventory> findByProductIdForUpdate(UUID productId);
}
