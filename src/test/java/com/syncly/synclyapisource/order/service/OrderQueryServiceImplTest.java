package com.syncly.synclyapisource.order.service;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.order.dto.OrderListFilter;
import com.syncly.synclyapisource.order.entity.Order;
import com.syncly.synclyapisource.order.entity.OrderItem;
import com.syncly.synclyapisource.order.repository.OrderItemRepository;
import com.syncly.synclyapisource.order.repository.OrderRepository;
import com.syncly.synclyapisource.order.service.impl.OrderQueryServiceImpl;
import com.syncly.synclyapisource.shop.entity.Shop;
import com.syncly.synclyapisource.shop.repository.ShopRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.math.BigDecimal;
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
class OrderQueryServiceImplTest {

    @Mock private ShopRepository      shopRepository;
    @Mock private OrderRepository     orderRepository;
    @Mock private OrderItemRepository orderItemRepository;

    @InjectMocks private OrderQueryServiceImpl service;

    private final UUID userId = UUID.randomUUID();
    private final UUID shopId = UUID.randomUUID();

    // ── getOrders — no shops ──────────────────────────────────────────────────

    @Test
    void getOrders_userHasNoShops_returnsEmptyPage() {
        when(shopRepository.findByUserIdAndDeletedAtIsNull(userId)).thenReturn(Flux.empty());

        StepVerifier.create(service.getOrders(userId, filter(10, null, null, null, null)))
                .assertNext(page -> {
                    assertThat(page.getItems()).isEmpty();
                    assertThat(page.getMeta().getHasNext()).isFalse();
                    assertThat(page.getMeta().getNextCursor()).isNull();
                })
                .verifyComplete();

        verifyNoInteractions(orderRepository);
    }

    // ── getOrders — first page, no filter ────────────────────────────────────

    @Test
    void getOrders_firstPage_hasNext_returnsLimitItemsAndCursor() {
        stubShop();
        Order o1 = order(), o2 = order(), o3 = order();
        // limit=2, fetchLimit=3 — repo returns 3 → hasNext=true
        when(orderRepository.findFirstPage(any(), eq(3))).thenReturn(Flux.just(o1, o2, o3));
        when(orderItemRepository.findByOrderIdIn(anyCollection())).thenReturn(Flux.empty());

        StepVerifier.create(service.getOrders(userId, filter(2, null, null, null, null)))
                .assertNext(page -> {
                    assertThat(page.getItems()).hasSize(2);
                    assertThat(page.getMeta().getHasNext()).isTrue();
                    assertThat(page.getMeta().getNextCursor()).isNotNull();
                    assertThat(page.getMeta().getLimit()).isEqualTo(2);
                })
                .verifyComplete();
    }

    @Test
    void getOrders_firstPage_lastPage_hasNextFalseAndNoCursor() {
        stubShop();
        when(orderRepository.findFirstPage(any(), eq(21))).thenReturn(Flux.just(order()));
        when(orderItemRepository.findByOrderIdIn(anyCollection())).thenReturn(Flux.empty());

        StepVerifier.create(service.getOrders(userId, filter(20, null, null, null, null)))
                .assertNext(page -> {
                    assertThat(page.getItems()).hasSize(1);
                    assertThat(page.getMeta().getHasNext()).isFalse();
                    assertThat(page.getMeta().getNextCursor()).isNull();
                })
                .verifyComplete();
    }

    @Test
    void getOrders_firstPage_emptyResult_returnsEmptyPage() {
        stubShop();
        when(orderRepository.findFirstPage(any(), anyInt())).thenReturn(Flux.empty());

        StepVerifier.create(service.getOrders(userId, filter(20, null, null, null, null)))
                .assertNext(page -> {
                    assertThat(page.getItems()).isEmpty();
                    assertThat(page.getMeta().getHasNext()).isFalse();
                })
                .verifyComplete();
    }

    // ── getOrders — first page, filter combos ─────────────────────────────────

    @Test
    void getOrders_firstPage_statusOnly_callsStatusQuery() {
        stubShop();
        when(orderRepository.findFirstPageByStatus(any(), eq("PENDING"), eq(21)))
                .thenReturn(Flux.just(order()));
        when(orderItemRepository.findByOrderIdIn(anyCollection())).thenReturn(Flux.empty());

        StepVerifier.create(service.getOrders(userId, filter(20, "PENDING", null, null, null)))
                .assertNext(page -> assertThat(page.getItems()).hasSize(1))
                .verifyComplete();

        verify(orderRepository).findFirstPageByStatus(any(), eq("PENDING"), eq(21));
        verify(orderRepository, never()).findFirstPage(any(), anyInt());
    }

    @Test
    void getOrders_firstPage_dateRangeOnly_callsDateRangeQuery() {
        stubShop();
        OffsetDateTime from = OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
        OffsetDateTime to   = OffsetDateTime.of(2026, 6, 1, 0, 0, 0, 0, ZoneOffset.UTC);
        when(orderRepository.findFirstPageByDateRange(any(), eq(from), eq(to), eq(21)))
                .thenReturn(Flux.just(order()));
        when(orderItemRepository.findByOrderIdIn(anyCollection())).thenReturn(Flux.empty());

        StepVerifier.create(service.getOrders(userId, filter(20, null, from, to, null)))
                .assertNext(page -> assertThat(page.getItems()).hasSize(1))
                .verifyComplete();

        verify(orderRepository).findFirstPageByDateRange(any(), eq(from), eq(to), eq(21));
    }

    @Test
    void getOrders_firstPage_statusAndDateRange_callsCombinedQuery() {
        stubShop();
        OffsetDateTime from = OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
        OffsetDateTime to   = OffsetDateTime.of(2026, 6, 1, 0, 0, 0, 0, ZoneOffset.UTC);
        when(orderRepository.findFirstPageByStatusAndDateRange(any(), eq("SHIPPED"), eq(from), eq(to), eq(21)))
                .thenReturn(Flux.just(order()));
        when(orderItemRepository.findByOrderIdIn(anyCollection())).thenReturn(Flux.empty());

        StepVerifier.create(service.getOrders(userId, filter(20, "SHIPPED", from, to, null)))
                .assertNext(page -> assertThat(page.getItems()).hasSize(1))
                .verifyComplete();

        verify(orderRepository).findFirstPageByStatusAndDateRange(any(), eq("SHIPPED"), eq(from), eq(to), eq(21));
    }

    // ── getOrders — cursor page, all filter combos ────────────────────────────

    @Test
    void getOrders_withCursor_noFilter_callsAfterCursorQuery() {
        stubShop();
        long millis = 1749800000000L;
        UUID oid = UUID.randomUUID();
        String cursor = encodeCursor(millis, oid);
        OffsetDateTime cursorTime = OffsetDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneOffset.UTC);

        when(orderRepository.findPageAfterCursor(any(), eq(cursorTime), eq(oid), eq(21)))
                .thenReturn(Flux.just(order()));
        when(orderItemRepository.findByOrderIdIn(anyCollection())).thenReturn(Flux.empty());

        StepVerifier.create(service.getOrders(userId, filter(20, null, null, null, cursor)))
                .assertNext(page -> assertThat(page.getItems()).hasSize(1))
                .verifyComplete();

        verify(orderRepository).findPageAfterCursor(any(), eq(cursorTime), eq(oid), eq(21));
        verify(orderRepository, never()).findFirstPage(any(), anyInt());
    }

    @Test
    void getOrders_withCursor_statusOnly_callsStatusAfterCursorQuery() {
        stubShop();
        long millis = 1749800000000L;
        UUID oid = UUID.randomUUID();
        String cursor = encodeCursor(millis, oid);
        OffsetDateTime cursorTime = OffsetDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneOffset.UTC);

        when(orderRepository.findPageByStatusAfterCursor(any(), eq("PENDING"), eq(cursorTime), eq(oid), eq(21)))
                .thenReturn(Flux.empty());

        StepVerifier.create(service.getOrders(userId, filter(20, "PENDING", null, null, cursor)))
                .assertNext(page -> assertThat(page.getItems()).isEmpty())
                .verifyComplete();

        verify(orderRepository).findPageByStatusAfterCursor(any(), eq("PENDING"), eq(cursorTime), eq(oid), eq(21));
    }

    @Test
    void getOrders_withCursor_dateRangeOnly_callsDateRangeAfterCursorQuery() {
        stubShop();
        long millis = 1749800000000L;
        UUID oid = UUID.randomUUID();
        String cursor = encodeCursor(millis, oid);
        OffsetDateTime cursorTime = OffsetDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneOffset.UTC);
        OffsetDateTime from = OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
        OffsetDateTime to   = OffsetDateTime.of(2026, 6, 1, 0, 0, 0, 0, ZoneOffset.UTC);

        when(orderRepository.findPageByDateRangeAfterCursor(any(), eq(from), eq(to), eq(cursorTime), eq(oid), eq(21)))
                .thenReturn(Flux.empty());

        StepVerifier.create(service.getOrders(userId, filter(20, null, from, to, cursor)))
                .assertNext(page -> assertThat(page.getItems()).isEmpty())
                .verifyComplete();

        verify(orderRepository).findPageByDateRangeAfterCursor(any(), eq(from), eq(to), eq(cursorTime), eq(oid), eq(21));
    }

    @Test
    void getOrders_withCursor_statusAndDateRange_callsCombinedAfterCursorQuery() {
        stubShop();
        long millis = 1749800000000L;
        UUID oid = UUID.randomUUID();
        String cursor = encodeCursor(millis, oid);
        OffsetDateTime cursorTime = OffsetDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneOffset.UTC);
        OffsetDateTime from = OffsetDateTime.of(2026, 1, 1, 0, 0, 0, 0, ZoneOffset.UTC);
        OffsetDateTime to   = OffsetDateTime.of(2026, 6, 1, 0, 0, 0, 0, ZoneOffset.UTC);

        when(orderRepository.findPageByStatusAndDateRangeAfterCursor(
                any(), eq("SHIPPED"), eq(from), eq(to), eq(cursorTime), eq(oid), eq(21)))
                .thenReturn(Flux.empty());

        StepVerifier.create(service.getOrders(userId, filter(20, "SHIPPED", from, to, cursor)))
                .assertNext(page -> assertThat(page.getItems()).isEmpty())
                .verifyComplete();

        verify(orderRepository).findPageByStatusAndDateRangeAfterCursor(
                any(), eq("SHIPPED"), eq(from), eq(to), eq(cursorTime), eq(oid), eq(21));
    }

    // ── getOrders — cursor edge cases ─────────────────────────────────────────

    @Test
    void getOrders_invalidCursor_throwsValidationError() {
        stubShop();

        StepVerifier.create(service.getOrders(userId, filter(20, null, null, null, "not!!valid")))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.VALIDATION_ERROR)
                .verify();
    }

    @Test
    void getOrders_limitClamped_respectsMax200() {
        stubShop();
        when(orderRepository.findFirstPage(any(), eq(201))).thenReturn(Flux.empty());

        StepVerifier.create(service.getOrders(userId, filter(9999, null, null, null, null)))
                .assertNext(page -> assertThat(page.getMeta().getLimit()).isEqualTo(200))
                .verifyComplete();
    }

    // ── getOrders — items enrichment ──────────────────────────────────────────

    @Test
    void getOrders_itemsEnrichedCorrectly() {
        stubShop();
        Order o = order();
        OrderItem item = OrderItem.builder()
                .id(UUID.randomUUID())
                .orderId(o.getId())
                .productName("T-Shirt")
                .platformSku("TS-001")
                .quantity(2)
                .unitPrice(BigDecimal.valueOf(99_000))
                .totalPrice(BigDecimal.valueOf(198_000))
                .build();

        when(orderRepository.findFirstPage(any(), eq(21))).thenReturn(Flux.just(o));
        when(orderItemRepository.findByOrderIdIn(anyCollection())).thenReturn(Flux.just(item));

        StepVerifier.create(service.getOrders(userId, filter(20, null, null, null, null)))
                .assertNext(page -> {
                    assertThat(page.getItems()).hasSize(1);
                    assertThat(page.getItems().get(0).getItems()).hasSize(1);
                    assertThat(page.getItems().get(0).getItems().get(0).getProductName())
                            .isEqualTo("T-Shirt");
                })
                .verifyComplete();
    }

    // ── getOrder — single order ───────────────────────────────────────────────

    @Test
    void getOrder_found_belongsToUserShop_returnsWithItems() {
        Order o = order();
        OrderItem item = OrderItem.builder()
                .id(UUID.randomUUID()).orderId(o.getId())
                .productName("Hoodie").quantity(1)
                .unitPrice(BigDecimal.valueOf(250_000))
                .totalPrice(BigDecimal.valueOf(250_000))
                .build();

        when(shopRepository.findByUserIdAndDeletedAtIsNull(userId))
                .thenReturn(Flux.just(shop(o.getShopId())));
        when(orderRepository.findById(o.getId())).thenReturn(Mono.just(o));
        when(orderItemRepository.findByOrderId(o.getId())).thenReturn(Flux.just(item));

        StepVerifier.create(service.getOrder(o.getId(), userId))
                .assertNext(resp -> {
                    assertThat(resp.getId()).isEqualTo(o.getId());
                    assertThat(resp.getItems()).hasSize(1);
                    assertThat(resp.getItems().get(0).getProductName()).isEqualTo("Hoodie");
                })
                .verifyComplete();
    }

    @Test
    void getOrder_orderNotFound_throwsOrderNotFound() {
        UUID orderId = UUID.randomUUID();
        when(shopRepository.findByUserIdAndDeletedAtIsNull(userId))
                .thenReturn(Flux.just(shop(shopId)));
        when(orderRepository.findById(orderId)).thenReturn(Mono.empty());

        StepVerifier.create(service.getOrder(orderId, userId))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.ORDER_NOT_FOUND)
                .verify();
    }

    @Test
    void getOrder_belongsToOtherShop_throwsForbidden() {
        Order o = order(); // o.shopId != user's shop
        when(shopRepository.findByUserIdAndDeletedAtIsNull(userId))
                .thenReturn(Flux.just(shop(UUID.randomUUID()))); // different shopId
        when(orderRepository.findById(o.getId())).thenReturn(Mono.just(o));

        StepVerifier.create(service.getOrder(o.getId(), userId))
                .expectErrorMatches(e -> e instanceof AppException &&
                        ((AppException) e).getErrorCode() == ErrorCode.FORBIDDEN)
                .verify();
    }

    // ── helpers ───────────────────────────────────────────────────────────────

    private void stubShop() {
        when(shopRepository.findByUserIdAndDeletedAtIsNull(userId))
                .thenReturn(Flux.just(shop(shopId)));
    }

    private Shop shop(UUID id) {
        return Shop.builder().id(id).userId(userId).build();
    }

    private Order order() {
        return Order.builder()
                .id(UUID.randomUUID())
                .shopId(shopId)
                .platformOrderId("PO-" + UUID.randomUUID())
                .status("PENDING")
                .totalAmount(BigDecimal.valueOf(100_000))
                .currency("VND")
                .createdAt(OffsetDateTime.now(ZoneOffset.UTC))
                .updatedAt(OffsetDateTime.now(ZoneOffset.UTC))
                .build();
    }

    private OrderListFilter filter(int limit, String status,
                                   OffsetDateTime from, OffsetDateTime to, String cursor) {
        OrderListFilter f = new OrderListFilter();
        f.setLimit(limit);
        f.setStatus(status);
        f.setFrom(from);
        f.setTo(to);
        f.setCursor(cursor);
        return f;
    }

    private String encodeCursor(long epochMilli, UUID id) {
        String raw = epochMilli + ":" + id;
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }
}
