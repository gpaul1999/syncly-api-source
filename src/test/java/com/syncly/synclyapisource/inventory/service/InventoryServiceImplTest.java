package com.syncly.synclyapisource.inventory.service;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.inventory.entity.Inventory;
import com.syncly.synclyapisource.inventory.entity.InventoryLog;
import com.syncly.synclyapisource.inventory.repository.InventoryLogRepository;
import com.syncly.synclyapisource.inventory.repository.InventoryRepository;
import com.syncly.synclyapisource.inventory.service.impl.InventoryServiceImpl;
import com.syncly.synclyapisource.notification.service.NotificationService;
import com.syncly.synclyapisource.product.entity.Product;
import com.syncly.synclyapisource.product.repository.ProductRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class InventoryServiceImplTest {

    @Mock private InventoryRepository    inventoryRepository;
    @Mock private InventoryLogRepository logRepository;
    @Mock private ProductRepository      productRepository;
    @Mock private NotificationService    notificationService;

    @InjectMocks private InventoryServiceImpl inventoryService;

    private final UUID productId = UUID.randomUUID();
    private final UUID userId    = UUID.randomUUID();
    private final UUID orderId   = UUID.randomUUID();

    // ── reserve ───────────────────────────────────────────────────────────────

    @Test
    void reserve_withSufficientStock_incrementsReservedQuantity() {
        // threshold=4: after reserve(3) → reserved=5, available=5 > 4 → no notification
        Inventory inv = inventory(productId, 10, 2, 4);
        when(inventoryRepository.findByProductIdForUpdate(productId)).thenReturn(Mono.just(inv));
        when(inventoryRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));
        when(logRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));

        StepVerifier.create(inventoryService.reserve(productId, 3, orderId))
                .verifyComplete();

        verify(inventoryRepository).save(argThat(saved -> saved.getReservedQuantity() == 5));
    }

    @Test
    void reserve_withInsufficientStock_throwsInventoryInsufficient() {
        Inventory inv = inventory(productId, 3, 2, 5);  // available = 1
        when(inventoryRepository.findByProductIdForUpdate(productId)).thenReturn(Mono.just(inv));

        StepVerifier.create(inventoryService.reserve(productId, 5, orderId))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.INVENTORY_INSUFFICIENT)
                .verify();

        verify(inventoryRepository, never()).save(any());
    }

    @Test
    void reserve_whenAvailableDropsToThreshold_sendsLowStockNotification() {
        // available after reserve = threshold (exactly at threshold → notify)
        Inventory inv = inventory(productId, 10, 4, 3); // available = 6, qty=10 reserved=4 threshold=3
        // reserving 3 → available = 10 - 7 = 3 = threshold → notify
        Product product = product(productId, userId, "Product A");

        when(inventoryRepository.findByProductIdForUpdate(productId)).thenReturn(Mono.just(inv));
        when(inventoryRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));
        when(logRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));
        when(productRepository.findById(productId)).thenReturn(Mono.just(product));
        when(notificationService.notifyLowStock(eq(userId), eq(productId), anyString(), anyInt(), anyInt()))
                .thenReturn(Mono.empty());

        StepVerifier.create(inventoryService.reserve(productId, 3, orderId))
                .verifyComplete();

        verify(notificationService).notifyLowStock(eq(userId), eq(productId), anyString(), eq(3), eq(3));
    }

    @Test
    void reserve_withNoInventoryRecord_completesWithoutError() {
        when(inventoryRepository.findByProductIdForUpdate(productId)).thenReturn(Mono.empty());

        StepVerifier.create(inventoryService.reserve(productId, 2, orderId))
                .verifyComplete();

        verify(inventoryRepository, never()).save(any());
    }

    // ── release ───────────────────────────────────────────────────────────────

    @Test
    void release_decrementsReservedQuantity() {
        Inventory inv = inventory(productId, 10, 5, 2);
        when(inventoryRepository.findByProductIdForUpdate(productId)).thenReturn(Mono.just(inv));
        when(inventoryRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));
        when(logRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));

        StepVerifier.create(inventoryService.release(productId, 3, orderId))
                .verifyComplete();

        verify(inventoryRepository).save(argThat(saved -> saved.getReservedQuantity() == 2));
    }

    @Test
    void release_whenReservedGoesNegative_clampedToZero() {
        Inventory inv = inventory(productId, 10, 1, 2);
        when(inventoryRepository.findByProductIdForUpdate(productId)).thenReturn(Mono.just(inv));
        when(inventoryRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));
        when(logRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));

        StepVerifier.create(inventoryService.release(productId, 5, orderId))
                .verifyComplete();

        // max(0, 1-5) = 0
        verify(inventoryRepository).save(argThat(saved -> saved.getReservedQuantity() == 0));
    }

    // ── deduct ────────────────────────────────────────────────────────────────

    @Test
    void deduct_decrementsQuantityAndReserved() {
        Inventory inv = inventory(productId, 10, 3, 2);
        when(inventoryRepository.findByProductIdForUpdate(productId)).thenReturn(Mono.just(inv));
        when(inventoryRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));
        when(logRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));

        // available after = 10 - 2 - 3 + 3 - 3 = ... let me compute properly:
        // deduct(qty=3): newQty = max(0, 10-3)=7, newReserved = max(0, 3-3)=0
        // available = 7 - 0 = 7 > threshold=2 → no notification
        StepVerifier.create(inventoryService.deduct(productId, 3, orderId))
                .verifyComplete();

        verify(inventoryRepository).save(argThat(saved ->
                saved.getQuantity() == 7 && saved.getReservedQuantity() == 0));
    }

    @Test
    void deduct_whenAvailableBecomesZero_sendsNotification() {
        // qty=3, reserved=2, threshold=5 → after deduct(3): qty=0, reserved=0, available=0 ≤ 5
        Inventory inv = inventory(productId, 3, 2, 5);
        Product product = product(productId, userId, "Low Item");

        when(inventoryRepository.findByProductIdForUpdate(productId)).thenReturn(Mono.just(inv));
        when(inventoryRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));
        when(logRepository.save(any())).thenAnswer(i -> Mono.just(i.getArgument(0)));
        when(productRepository.findById(productId)).thenReturn(Mono.just(product));
        when(notificationService.notifyLowStock(any(), any(), any(), anyInt(), anyInt()))
                .thenReturn(Mono.empty());

        StepVerifier.create(inventoryService.deduct(productId, 3, orderId))
                .verifyComplete();

        verify(notificationService).notifyLowStock(any(), any(), any(), eq(0), eq(5));
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private Inventory inventory(UUID pid, int qty, int reserved, int threshold) {
        return Inventory.builder()
                .id(UUID.randomUUID())
                .productId(pid)
                .quantity(qty)
                .reservedQuantity(reserved)
                .lowStockThreshold(threshold)
                .updatedAt(OffsetDateTime.now())
                .build();
    }

    private Product product(UUID pid, UUID uid, String name) {
        return Product.builder()
                .id(pid)
                .userId(uid)
                .name(name)
                .build();
    }
}
