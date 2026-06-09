package com.syncly.synclyapisource.inventory.service;

import com.syncly.synclyapisource.order.entity.Order;
import com.syncly.synclyapisource.order.entity.OrderItem;
import com.syncly.synclyapisource.order.repository.OrderItemRepository;
import com.syncly.synclyapisource.product.entity.ProductMapping;
import com.syncly.synclyapisource.product.repository.ProductMappingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryEventHandlerTest {

    @Mock private InventoryService          inventoryService;
    @Mock private OrderItemRepository       orderItemRepository;
    @Mock private ProductMappingRepository  productMappingRepository;

    @InjectMocks private InventoryEventHandler handler;

    private final UUID shopId     = UUID.randomUUID();
    private final UUID orderId    = UUID.randomUUID();
    private final UUID productId  = UUID.randomUUID();

    // ── CONFIRMED → reserve ───────────────────────────────────────────────────

    @Test
    void onStatusChanged_CONFIRMED_callsReserveForMappedItems() {
        Order order = order(orderId, shopId);
        OrderItem item = orderItem(orderId, "SKU-001", 2);
        ProductMapping mapping = mapping(shopId, "SKU-001", productId);

        when(orderItemRepository.findByOrderId(orderId)).thenReturn(Flux.just(item));
        when(productMappingRepository.findByShopIdAndPlatformSku(shopId, "SKU-001"))
                .thenReturn(Mono.just(mapping));
        when(inventoryService.reserve(productId, 2, orderId)).thenReturn(Mono.empty());

        StepVerifier.create(handler.onStatusChanged(order, "PENDING", "CONFIRMED"))
                .verifyComplete();

        verify(inventoryService).reserve(productId, 2, orderId);
        verify(inventoryService, never()).release(any(), anyInt(), any());
        verify(inventoryService, never()).deduct(any(), anyInt(), any());
    }

    // ── CANCELLED → release ───────────────────────────────────────────────────

    @Test
    void onStatusChanged_CANCELLED_callsReleaseForMappedItems() {
        Order order = order(orderId, shopId);
        OrderItem item = orderItem(orderId, "SKU-001", 3);
        ProductMapping mapping = mapping(shopId, "SKU-001", productId);

        when(orderItemRepository.findByOrderId(orderId)).thenReturn(Flux.just(item));
        when(productMappingRepository.findByShopIdAndPlatformSku(shopId, "SKU-001"))
                .thenReturn(Mono.just(mapping));
        when(inventoryService.release(productId, 3, orderId)).thenReturn(Mono.empty());

        StepVerifier.create(handler.onStatusChanged(order, "CONFIRMED", "CANCELLED"))
                .verifyComplete();

        verify(inventoryService).release(productId, 3, orderId);
    }

    // ── RETURNING → release ───────────────────────────────────────────────────

    @Test
    void onStatusChanged_RETURNING_callsRelease() {
        Order order = order(orderId, shopId);
        OrderItem item = orderItem(orderId, "SKU-001", 1);
        ProductMapping mapping = mapping(shopId, "SKU-001", productId);

        when(orderItemRepository.findByOrderId(orderId)).thenReturn(Flux.just(item));
        when(productMappingRepository.findByShopIdAndPlatformSku(shopId, "SKU-001"))
                .thenReturn(Mono.just(mapping));
        when(inventoryService.release(productId, 1, orderId)).thenReturn(Mono.empty());

        StepVerifier.create(handler.onStatusChanged(order, "SHIPPING", "RETURNING"))
                .verifyComplete();

        verify(inventoryService).release(productId, 1, orderId);
    }

    // ── DELIVERED → deduct ────────────────────────────────────────────────────

    @Test
    void onStatusChanged_DELIVERED_callsDeductForMappedItems() {
        Order order = order(orderId, shopId);
        OrderItem item = orderItem(orderId, "SKU-001", 2);
        ProductMapping mapping = mapping(shopId, "SKU-001", productId);

        when(orderItemRepository.findByOrderId(orderId)).thenReturn(Flux.just(item));
        when(productMappingRepository.findByShopIdAndPlatformSku(shopId, "SKU-001"))
                .thenReturn(Mono.just(mapping));
        when(inventoryService.deduct(productId, 2, orderId)).thenReturn(Mono.empty());

        StepVerifier.create(handler.onStatusChanged(order, "SHIPPING", "DELIVERED"))
                .verifyComplete();

        verify(inventoryService).deduct(productId, 2, orderId);
    }

    // ── unknown status → no-op ────────────────────────────────────────────────

    @Test
    void onStatusChanged_SHIPPING_doesNothing() {
        Order order = order(orderId, shopId);

        StepVerifier.create(handler.onStatusChanged(order, "CONFIRMED", "SHIPPING"))
                .verifyComplete();

        verifyNoInteractions(orderItemRepository);
        verifyNoInteractions(inventoryService);
    }

    // ── no product mapping → skip silently ───────────────────────────────────

    @Test
    void onStatusChanged_noProductMapping_skipsWithoutError() {
        Order order = order(orderId, shopId);
        OrderItem item = orderItem(orderId, "SKU-UNMAPPED", 1);

        when(orderItemRepository.findByOrderId(orderId)).thenReturn(Flux.just(item));
        when(productMappingRepository.findByShopIdAndPlatformSku(shopId, "SKU-UNMAPPED"))
                .thenReturn(Mono.empty());

        StepVerifier.create(handler.onStatusChanged(order, "PENDING", "CONFIRMED"))
                .verifyComplete();

        verifyNoInteractions(inventoryService);
    }

    // ── item with no SKU → skip ───────────────────────────────────────────────

    @Test
    void onStatusChanged_itemWithNullSku_isFilteredOut() {
        Order order = order(orderId, shopId);
        OrderItem item = orderItem(orderId, null, 1);

        when(orderItemRepository.findByOrderId(orderId)).thenReturn(Flux.just(item));

        StepVerifier.create(handler.onStatusChanged(order, "PENDING", "CONFIRMED"))
                .verifyComplete();

        verifyNoInteractions(productMappingRepository);
        verifyNoInteractions(inventoryService);
    }

    // ── inventory failure is swallowed ────────────────────────────────────────

    @Test
    void onStatusChanged_inventoryError_completesWithoutPropagating() {
        Order order = order(orderId, shopId);
        OrderItem item = orderItem(orderId, "SKU-001", 1);
        ProductMapping mapping = mapping(shopId, "SKU-001", productId);

        when(orderItemRepository.findByOrderId(orderId)).thenReturn(Flux.just(item));
        when(productMappingRepository.findByShopIdAndPlatformSku(shopId, "SKU-001"))
                .thenReturn(Mono.just(mapping));
        when(inventoryService.reserve(productId, 1, orderId))
                .thenReturn(Mono.error(new RuntimeException("DB error")));

        StepVerifier.create(handler.onStatusChanged(order, "PENDING", "CONFIRMED"))
                .verifyComplete();
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private Order order(UUID id, UUID shopId) {
        return Order.builder()
                .id(id)
                .shopId(shopId)
                .platformOrderId("ORDER-X")
                .status("PENDING")
                .totalAmount(BigDecimal.ZERO)
                .build();
    }

    private OrderItem orderItem(UUID orderId, String sku, int qty) {
        return OrderItem.builder()
                .id(UUID.randomUUID())
                .orderId(orderId)
                .platformSku(sku)
                .productName("Test Product")
                .quantity(qty)
                .unitPrice(BigDecimal.TEN)
                .totalPrice(BigDecimal.TEN)
                .build();
    }

    private ProductMapping mapping(UUID shopId, String sku, UUID productId) {
        return ProductMapping.builder()
                .id(UUID.randomUUID())
                .shopId(shopId)
                .platformSku(sku)
                .productId(productId)
                .build();
    }
}
