package com.syncly.synclyapisource.product.service;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.inventory.repository.InventoryRepository;
import com.syncly.synclyapisource.product.dto.ProductListFilter;
import com.syncly.synclyapisource.product.dto.ProductRequest;
import com.syncly.synclyapisource.product.entity.Product;
import com.syncly.synclyapisource.product.repository.ProductMappingRepository;
import com.syncly.synclyapisource.product.repository.ProductRepository;
import com.syncly.synclyapisource.product.service.impl.ProductServiceImpl;
import com.syncly.synclyapisource.shop.repository.ShopRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ProductServiceImplTest {

    @Mock private ProductRepository        productRepository;
    @Mock private ProductMappingRepository mappingRepository;
    @Mock private InventoryRepository      inventoryRepository;
    @Mock private ShopRepository           shopRepository;

    @InjectMocks private ProductServiceImpl productService;

    private final UUID userId = UUID.randomUUID();

    // ── getProducts — pagination ──────────────────────────────────────────────

    @Test
    void getProducts_firstPageFull_hasNextTrueAndCursorSet() {
        // limit=2, fetchLimit=3 → repo returns 3 → hasNext=true
        ProductListFilter filter = filter(2, null);

        Product p1 = product(), p2 = product(), p3 = product();
        when(productRepository.findPageByUserId(userId, 3)).thenReturn(Flux.just(p1, p2, p3));
        when(inventoryRepository.findByProductId(any())).thenReturn(Mono.empty());

        StepVerifier.create(productService.getProducts(userId, filter))
                .assertNext(page -> {
                    assertThat(page.getItems()).hasSize(2);
                    assertThat(page.getMeta().getHasNext()).isTrue();
                    assertThat(page.getMeta().getNextCursor()).isNotNull().isNotBlank();
                    assertThat(page.getMeta().getLimit()).isEqualTo(2);
                })
                .verifyComplete();
    }

    @Test
    void getProducts_firstPagePartial_hasNextFalseAndNoCursor() {
        // limit=20, repo returns only 1 item → hasNext=false
        ProductListFilter filter = filter(20, null);

        when(productRepository.findPageByUserId(userId, 21)).thenReturn(Flux.just(product()));
        when(inventoryRepository.findByProductId(any())).thenReturn(Mono.empty());

        StepVerifier.create(productService.getProducts(userId, filter))
                .assertNext(page -> {
                    assertThat(page.getItems()).hasSize(1);
                    assertThat(page.getMeta().getHasNext()).isFalse();
                    assertThat(page.getMeta().getNextCursor()).isNull();
                })
                .verifyComplete();
    }

    @Test
    void getProducts_emptyResult_returnsEmptyPage() {
        ProductListFilter filter = filter(20, null);
        when(productRepository.findPageByUserId(userId, 21)).thenReturn(Flux.empty());

        StepVerifier.create(productService.getProducts(userId, filter))
                .assertNext(page -> {
                    assertThat(page.getItems()).isEmpty();
                    assertThat(page.getMeta().getHasNext()).isFalse();
                    assertThat(page.getMeta().getNextCursor()).isNull();
                })
                .verifyComplete();
    }

    @Test
    void getProducts_withValidCursor_callsCursorRepository() {
        long millis = 1705296000000L;
        UUID pid = UUID.fromString("550e8400-e29b-41d4-a716-446655440000");
        String cursor = encodeCursor(millis, pid);
        OffsetDateTime cursorTime = OffsetDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneOffset.UTC);

        ProductListFilter filter = filter(20, cursor);
        when(productRepository.findPageByUserIdAfterCursor(userId, cursorTime, pid, 21))
                .thenReturn(Flux.empty());

        StepVerifier.create(productService.getProducts(userId, filter))
                .assertNext(page -> assertThat(page.getItems()).isEmpty())
                .verifyComplete();

        verify(productRepository).findPageByUserIdAfterCursor(userId, cursorTime, pid, 21);
        verify(productRepository, never()).findPageByUserId(any(), anyInt());
    }

    @Test
    void getProducts_withInvalidCursor_throwsValidationError() {
        ProductListFilter filter = filter(20, "not-a-valid-cursor!!!");

        StepVerifier.create(productService.getProducts(userId, filter))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.VALIDATION_ERROR)
                .verify();
    }

    @Test
    void getProducts_limitClamped_respectsMaxOf100() {
        // getSafeLimit() clamps to max 100
        ProductListFilter filter = filter(9999, null);
        when(productRepository.findPageByUserId(userId, 101)).thenReturn(Flux.empty());

        StepVerifier.create(productService.getProducts(userId, filter))
                .assertNext(page -> assertThat(page.getMeta().getLimit()).isEqualTo(100))
                .verifyComplete();
    }

    // ── getProduct ────────────────────────────────────────────────────────────

    @Test
    void getProduct_found_returnsProductWithNullInventory() {
        Product p = product();
        when(productRepository.findByIdAndUserIdAndDeletedAtIsNull(p.getId(), userId))
                .thenReturn(Mono.just(p));
        when(inventoryRepository.findByProductId(p.getId())).thenReturn(Mono.empty());

        StepVerifier.create(productService.getProduct(p.getId(), userId))
                .assertNext(resp -> {
                    assertThat(resp.getId()).isEqualTo(p.getId());
                    assertThat(resp.getInventory()).isNull();
                })
                .verifyComplete();
    }

    @Test
    void getProduct_notFound_throwsProductNotFound() {
        UUID id = UUID.randomUUID();
        when(productRepository.findByIdAndUserIdAndDeletedAtIsNull(id, userId))
                .thenReturn(Mono.empty());

        StepVerifier.create(productService.getProduct(id, userId))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.PRODUCT_NOT_FOUND)
                .verify();
    }

    // ── createProduct ─────────────────────────────────────────────────────────

    @Test
    void createProduct_savesEntityAndReturnsResponse() {
        ProductRequest req = new ProductRequest();
        req.setName("T-Shirt");
        req.setInternalSku("TS-001");

        when(productRepository.save(any(Product.class)))
                .thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(productService.createProduct(userId, req))
                .assertNext(resp -> {
                    assertThat(resp.getName()).isEqualTo("T-Shirt");
                    assertThat(resp.getInternalSku()).isEqualTo("TS-001");
                    assertThat(resp.getId()).isNotNull();
                })
                .verifyComplete();

        verify(productRepository).save(argThat(p ->
                p.getUserId().equals(userId) && "T-Shirt".equals(p.getName())));
    }

    // ── deleteProduct ─────────────────────────────────────────────────────────

    @Test
    void deleteProduct_setsDeletedAt() {
        Product p = product();
        when(productRepository.findByIdAndUserIdAndDeletedAtIsNull(p.getId(), userId))
                .thenReturn(Mono.just(p));
        when(productRepository.save(any(Product.class)))
                .thenAnswer(inv -> Mono.just(inv.getArgument(0)));

        StepVerifier.create(productService.deleteProduct(p.getId(), userId))
                .verifyComplete();

        verify(productRepository).save(argThat(saved -> saved.getDeletedAt() != null));
    }

    @Test
    void deleteProduct_notFound_throwsProductNotFound() {
        UUID id = UUID.randomUUID();
        when(productRepository.findByIdAndUserIdAndDeletedAtIsNull(id, userId))
                .thenReturn(Mono.empty());

        StepVerifier.create(productService.deleteProduct(id, userId))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.PRODUCT_NOT_FOUND)
                .verify();

        verify(productRepository, never()).save(any());
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private Product product() {
        return Product.builder()
                .id(UUID.randomUUID())
                .userId(userId)
                .name("Product")
                .internalSku("SKU-001")
                .createdAt(OffsetDateTime.now())
                .updatedAt(OffsetDateTime.now())
                .build();
    }

    private ProductListFilter filter(int limit, String cursor) {
        ProductListFilter f = new ProductListFilter();
        f.setLimit(limit);
        f.setCursor(cursor);
        return f;
    }

    private String encodeCursor(long epochMilli, UUID id) {
        String raw = epochMilli + ":" + id;
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }
}
