package com.syncly.synclyapisource.inventory.service.impl;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.inventory.dto.AdjustInventoryRequest;
import com.syncly.synclyapisource.inventory.dto.InventoryResponse;
import com.syncly.synclyapisource.inventory.dto.SetInventoryRequest;
import com.syncly.synclyapisource.inventory.entity.Inventory;
import com.syncly.synclyapisource.inventory.entity.InventoryLog;
import com.syncly.synclyapisource.inventory.repository.InventoryLogRepository;
import com.syncly.synclyapisource.inventory.repository.InventoryRepository;
import com.syncly.synclyapisource.inventory.service.InventoryService;
import com.syncly.synclyapisource.notification.service.NotificationService;
import com.syncly.synclyapisource.product.repository.ProductRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Slf4j
public class InventoryServiceImpl implements InventoryService {

    private final InventoryRepository inventoryRepository;
    private final InventoryLogRepository logRepository;
    private final ProductRepository productRepository;
    private final NotificationService notificationService;

    // ── Public API ────────────────────────────────────────────────────────────

    @Override
    public Mono<InventoryResponse> getInventory(UUID productId, UUID userId) {
        return verifyProductOwnership(productId, userId)
                .then(inventoryRepository.findByProductId(productId))
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.INVENTORY_NOT_FOUND,
                        "Inventory not initialized for product: " + productId)))
                .map(InventoryResponse::from);
    }

    @Override
    @Transactional
    public Mono<InventoryResponse> setInventory(UUID productId, UUID userId, SetInventoryRequest request) {
        return verifyProductOwnership(productId, userId)
                .then(inventoryRepository.findByProductId(productId)
                        .flatMap(existing -> {
                            int oldQty = existing.getQuantity();
                            existing.setQuantity(request.getQuantity());
                            existing.setLowStockThreshold(
                                    request.getLowStockThreshold() != null
                                            ? request.getLowStockThreshold()
                                            : existing.getLowStockThreshold());
                            existing.setUpdatedAt(OffsetDateTime.now());
                            return inventoryRepository.save(existing)
                                    .flatMap(saved ->
                                            appendLog(productId, request.getQuantity() - oldQty,
                                                    "MANUAL", null)
                                                    .thenReturn(saved));
                        })
                        .switchIfEmpty(Mono.defer(() -> {
                            Inventory inv = Inventory.builder()
                                    .id(UUID.randomUUID())
                                    .productId(productId)
                                    .quantity(request.getQuantity())
                                    .reservedQuantity(0)
                                    .lowStockThreshold(
                                            request.getLowStockThreshold() != null
                                                    ? request.getLowStockThreshold() : 5)
                                    .updatedAt(OffsetDateTime.now())
                                    .build();
                            return inventoryRepository.save(inv)
                                    .flatMap(saved ->
                                            appendLog(productId, request.getQuantity(), "RESTOCK", null)
                                                    .thenReturn(saved));
                        })))
                .map(InventoryResponse::from);
    }

    @Override
    @Transactional
    public Mono<InventoryResponse> adjustInventory(UUID productId, UUID userId,
                                                    AdjustInventoryRequest request) {
        return verifyProductOwnership(productId, userId)
                .then(inventoryRepository.findByProductIdForUpdate(productId))
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.INVENTORY_NOT_FOUND,
                        "Inventory not initialized for product: " + productId)))
                .flatMap(inv -> {
                    int newQty = inv.getQuantity() + request.getDelta();
                    if (newQty < 0) {
                        return Mono.error(new AppException(ErrorCode.INVENTORY_INSUFFICIENT,
                                "Adjustment would result in negative stock"));
                    }
                    if (newQty < inv.getReservedQuantity()) {
                        return Mono.error(new AppException(ErrorCode.INVENTORY_INSUFFICIENT,
                                "Cannot reduce stock below reserved quantity " + inv.getReservedQuantity()));
                    }
                    inv.setQuantity(newQty);
                    inv.setUpdatedAt(OffsetDateTime.now());
                    return inventoryRepository.save(inv)
                            .flatMap(saved -> {
                                String reason = request.getDelta() >= 0 ? "RESTOCK" : "MANUAL";
                                return appendLog(productId, request.getDelta(), reason, null)
                                        .thenReturn(saved);
                            });
                })
                .map(InventoryResponse::from);
    }

    // ── Internal locking operations ───────────────────────────────────────────

    /**
     * Reserves quantity from available stock (quantity - reserved_quantity).
     * Acquires a row-level lock to prevent concurrent oversell.
     */
    @Override
    @Transactional
    public Mono<Void> reserve(UUID productId, int quantity, UUID orderId) {
        return inventoryRepository.findByProductIdForUpdate(productId)
                .switchIfEmpty(Mono.empty())   // no inventory record = skip silently
                .flatMap(inv -> {
                    int available = inv.getQuantity() - inv.getReservedQuantity();
                    if (available < quantity) {
                        return Mono.error(new AppException(ErrorCode.INVENTORY_INSUFFICIENT,
                                "Available: " + available + ", required: " + quantity
                                        + " for product " + productId));
                    }
                    inv.setReservedQuantity(inv.getReservedQuantity() + quantity);
                    inv.setUpdatedAt(OffsetDateTime.now());
                    return inventoryRepository.save(inv)
                            .flatMap(saved -> appendLog(productId, 0, "ORDER_CONFIRMED", orderId)
                                    .then(notifyLowStockIfNeeded(saved)));
                });
    }

    /**
     * Releases a reservation (e.g. order cancelled or returned).
     */
    @Override
    @Transactional
    public Mono<Void> release(UUID productId, int quantity, UUID orderId) {
        return inventoryRepository.findByProductIdForUpdate(productId)
                .switchIfEmpty(Mono.empty())
                .flatMap(inv -> {
                    int newReserved = Math.max(0, inv.getReservedQuantity() - quantity);
                    inv.setReservedQuantity(newReserved);
                    inv.setUpdatedAt(OffsetDateTime.now());
                    return inventoryRepository.save(inv)
                            .then(appendLog(productId, 0, "ORDER_CANCELLED", orderId));
                });
    }

    /**
     * Permanently deducts stock when an order is delivered.
     * Decrements both quantity and reserved_quantity.
     */
    @Override
    @Transactional
    public Mono<Void> deduct(UUID productId, int quantity, UUID orderId) {
        return inventoryRepository.findByProductIdForUpdate(productId)
                .switchIfEmpty(Mono.empty())
                .flatMap(inv -> {
                    int newQty = Math.max(0, inv.getQuantity() - quantity);
                    int newReserved = Math.max(0, inv.getReservedQuantity() - quantity);
                    inv.setQuantity(newQty);
                    inv.setReservedQuantity(newReserved);
                    inv.setUpdatedAt(OffsetDateTime.now());
                    return inventoryRepository.save(inv)
                            .flatMap(saved -> appendLog(productId, -quantity, "ORDER_DELIVERED", orderId)
                                    .then(notifyLowStockIfNeeded(saved)));
                });
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private Mono<Void> verifyProductOwnership(UUID productId, UUID userId) {
        return productRepository.findByIdAndUserIdAndDeletedAtIsNull(productId, userId)
                .switchIfEmpty(Mono.error(new AppException(ErrorCode.PRODUCT_NOT_FOUND,
                        "Product not found: " + productId)))
                .then();
    }

    private Mono<Void> notifyLowStockIfNeeded(Inventory inv) {
        int available = inv.getQuantity() - inv.getReservedQuantity();
        if (available > inv.getLowStockThreshold()) return Mono.empty();
        return productRepository.findById(inv.getProductId())
                .flatMap(product -> notificationService.notifyLowStock(
                        product.getUserId(), product.getId(), product.getName(),
                        available, inv.getLowStockThreshold()))
                .onErrorResume(e -> {
                    log.warn("Low stock notification failed for product {}: {}",
                            inv.getProductId(), e.getMessage());
                    return Mono.empty();
                });
    }

    private Mono<Void> appendLog(UUID productId, int change, String reason, UUID orderId) {
        InventoryLog entry = InventoryLog.builder()
                .id(UUID.randomUUID())
                .productId(productId)
                .change(change)
                .reason(reason)
                .orderId(orderId)
                .createdAt(OffsetDateTime.now())
                .build();
        return logRepository.save(entry).then();
    }
}
