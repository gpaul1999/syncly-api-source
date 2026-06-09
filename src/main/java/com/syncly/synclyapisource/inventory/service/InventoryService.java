package com.syncly.synclyapisource.inventory.service;

import com.syncly.synclyapisource.inventory.dto.AdjustInventoryRequest;
import com.syncly.synclyapisource.inventory.dto.InventoryResponse;
import com.syncly.synclyapisource.inventory.dto.SetInventoryRequest;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface InventoryService {

    /** Returns inventory for a product owned by this user. */
    Mono<InventoryResponse> getInventory(UUID productId, UUID userId);

    /** Creates or overwrites inventory record for the product. */
    Mono<InventoryResponse> setInventory(UUID productId, UUID userId, SetInventoryRequest request);

    /** Adds delta to quantity (positive = restock, negative = manual deduction). */
    Mono<InventoryResponse> adjustInventory(UUID productId, UUID userId, AdjustInventoryRequest request);

    // ── Internal: called by InventoryEventHandler on order status transitions ──

    /** Reserves qty from available stock when order is CONFIRMED. Throws on oversell. */
    Mono<Void> reserve(UUID productId, int quantity, UUID orderId);

    /** Releases a previous reservation when order is CANCELLED or RETURNING. */
    Mono<Void> release(UUID productId, int quantity, UUID orderId);

    /** Permanently deducts qty from total stock when order is DELIVERED. */
    Mono<Void> deduct(UUID productId, int quantity, UUID orderId);
}
