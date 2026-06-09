package com.syncly.synclyapisource.inventory.service;

import com.syncly.synclyapisource.order.entity.Order;
import com.syncly.synclyapisource.order.entity.OrderItem;
import com.syncly.synclyapisource.order.repository.OrderItemRepository;
import com.syncly.synclyapisource.product.repository.ProductMappingRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.util.UUID;

/**
 * Bridges order status transitions to inventory operations.
 * Keeps OrderSyncServiceImpl decoupled from inventory logic.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class InventoryEventHandler {

    private final InventoryService inventoryService;
    private final OrderItemRepository orderItemRepository;
    private final ProductMappingRepository productMappingRepository;

    /**
     * Called after an order's status changes. Triggers the appropriate
     * inventory operation for each order item that has a product mapping.
     * Errors are swallowed so inventory failures never block order sync.
     */
    public Mono<Void> onStatusChanged(Order order, String fromStatus, String toStatus) {
        return switch (toStatus) {
            case "CONFIRMED"  -> applyToItems(order, this::doReserve);
            case "CANCELLED",
                 "RETURNING"  -> applyToItems(order, this::doRelease);
            case "DELIVERED"  -> applyToItems(order, this::doDeduct);
            default           -> Mono.empty();
        };
    }

    // ── Per-item dispatchers ──────────────────────────────────────────────────

    @FunctionalInterface
    private interface InventoryAction {
        Mono<Void> apply(UUID productId, int qty, UUID orderId);
    }

    private Mono<Void> applyToItems(Order order, InventoryAction action) {
        return orderItemRepository.findByOrderId(order.getId())
                .filter(item -> item.getPlatformSku() != null && !item.getPlatformSku().isBlank())
                .flatMap(item ->
                        productMappingRepository
                                .findByShopIdAndPlatformSku(order.getShopId(), item.getPlatformSku())
                                .flatMap(mapping ->
                                        action.apply(mapping.getProductId(), item.getQuantity(), order.getId())
                                                .onErrorResume(e -> {
                                                    log.warn("Inventory action failed for product {} order {}: {}",
                                                            mapping.getProductId(), order.getId(), e.getMessage());
                                                    return Mono.empty();
                                                }))
                                .switchIfEmpty(Mono.empty()) // no mapping → no inventory tracking
                )
                .then();
    }

    private Mono<Void> doReserve(UUID productId, int qty, UUID orderId) {
        return inventoryService.reserve(productId, qty, orderId);
    }

    private Mono<Void> doRelease(UUID productId, int qty, UUID orderId) {
        return inventoryService.release(productId, qty, orderId);
    }

    private Mono<Void> doDeduct(UUID productId, int qty, UUID orderId) {
        return inventoryService.deduct(productId, qty, orderId);
    }
}
