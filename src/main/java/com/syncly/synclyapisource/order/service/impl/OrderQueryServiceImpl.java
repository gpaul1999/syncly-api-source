package com.syncly.synclyapisource.order.service.impl;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.common.response.MetaData;
import com.syncly.synclyapisource.order.dto.OrderItemResponse;
import com.syncly.synclyapisource.order.dto.OrderListFilter;
import com.syncly.synclyapisource.order.dto.OrderPage;
import com.syncly.synclyapisource.order.dto.OrderResponse;
import com.syncly.synclyapisource.order.entity.Order;
import com.syncly.synclyapisource.order.repository.OrderItemRepository;
import com.syncly.synclyapisource.order.repository.OrderRepository;
import com.syncly.synclyapisource.order.service.OrderQueryService;
import com.syncly.synclyapisource.shop.repository.ShopRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class OrderQueryServiceImpl implements OrderQueryService {

    private final ShopRepository shopRepository;
    private final OrderRepository orderRepository;
    private final OrderItemRepository orderItemRepository;

    @Override
    public Mono<OrderPage> getOrders(UUID userId, OrderListFilter filter) {
        int limit = filter.getSafeLimit();
        int fetchLimit = limit + 1;

        return shopRepository.findByUserIdAndDeletedAtIsNull(userId)
                .map(shop -> shop.getId())
                .collectList()
                .flatMap(shopIds -> {
                    if (shopIds.isEmpty()) {
                        return Mono.just(emptyPage(limit));
                    }

                    UUID[] ids = shopIds.toArray(new UUID[0]);
                    boolean hasStatus = filter.getStatus() != null && !filter.getStatus().isBlank();
                    boolean hasDateRange = filter.getFrom() != null && filter.getTo() != null;
                    boolean hasCursor = filter.getCursor() != null && !filter.getCursor().isBlank();

                    Flux<Order> orderFlux;
                    if (hasCursor) {
                        CursorValues cv = decodeCursor(filter.getCursor());
                        if (hasStatus && hasDateRange) {
                            orderFlux = orderRepository.findPageByStatusAndDateRangeAfterCursor(
                                    ids, filter.getStatus(), filter.getFrom(), filter.getTo(),
                                    cv.createdAt(), cv.id(), fetchLimit);
                        } else if (hasStatus) {
                            orderFlux = orderRepository.findPageByStatusAfterCursor(
                                    ids, filter.getStatus(), cv.createdAt(), cv.id(), fetchLimit);
                        } else if (hasDateRange) {
                            orderFlux = orderRepository.findPageByDateRangeAfterCursor(
                                    ids, filter.getFrom(), filter.getTo(),
                                    cv.createdAt(), cv.id(), fetchLimit);
                        } else {
                            orderFlux = orderRepository.findPageAfterCursor(
                                    ids, cv.createdAt(), cv.id(), fetchLimit);
                        }
                    } else {
                        if (hasStatus && hasDateRange) {
                            orderFlux = orderRepository.findFirstPageByStatusAndDateRange(
                                    ids, filter.getStatus(), filter.getFrom(), filter.getTo(), fetchLimit);
                        } else if (hasStatus) {
                            orderFlux = orderRepository.findFirstPageByStatus(
                                    ids, filter.getStatus(), fetchLimit);
                        } else if (hasDateRange) {
                            orderFlux = orderRepository.findFirstPageByDateRange(
                                    ids, filter.getFrom(), filter.getTo(), fetchLimit);
                        } else {
                            orderFlux = orderRepository.findFirstPage(ids, fetchLimit);
                        }
                    }

                    return orderFlux.collectList().flatMap(orders -> buildPage(orders, limit));
                });
    }

    @Override
    public Mono<OrderResponse> getOrder(UUID orderId, UUID userId) {
        return shopRepository.findByUserIdAndDeletedAtIsNull(userId)
                .map(shop -> shop.getId())
                .collectList()
                .flatMap(shopIds -> orderRepository.findById(orderId)
                        .switchIfEmpty(Mono.error(new AppException(ErrorCode.ORDER_NOT_FOUND,
                                "Order not found: " + orderId)))
                        .flatMap(order -> {
                            if (!shopIds.contains(order.getShopId())) {
                                return Mono.error(new AppException(ErrorCode.FORBIDDEN,
                                        "Access denied to order: " + orderId));
                            }
                            return orderItemRepository.findByOrderId(orderId)
                                    .map(OrderItemResponse::from)
                                    .collectList()
                                    .map(items -> OrderResponse.from(order, items));
                        }));
    }

    private Mono<OrderPage> buildPage(List<Order> fetched, int limit) {
        boolean hasNext = fetched.size() > limit;
        List<Order> page = hasNext ? fetched.subList(0, limit) : fetched;
        String nextCursor = hasNext ? encodeCursor(page.get(page.size() - 1)) : null;

        if (page.isEmpty()) {
            return Mono.just(emptyPage(limit));
        }

        List<UUID> orderIds = page.stream().map(Order::getId).collect(Collectors.toList());
        return orderItemRepository.findByOrderIdIn(orderIds)
                .collectMultimap(item -> item.getOrderId())
                .map(itemsByOrderId -> {
                    List<OrderResponse> responses = page.stream()
                            .map(order -> {
                                List<OrderItemResponse> items = itemsByOrderId
                                        .getOrDefault(order.getId(), List.of())
                                        .stream()
                                        .map(OrderItemResponse::from)
                                        .collect(Collectors.toList());
                                return OrderResponse.from(order, items);
                            })
                            .collect(Collectors.toList());
                    return new OrderPage(responses, MetaData.builder()
                            .limit(limit)
                            .hasNext(hasNext)
                            .nextCursor(nextCursor)
                            .build());
                });
    }

    private OrderPage emptyPage(int limit) {
        return new OrderPage(List.of(), MetaData.builder()
                .limit(limit)
                .hasNext(false)
                .build());
    }

    // ── Cursor helpers ────────────────────────────────────────────────────────

    private record CursorValues(OffsetDateTime createdAt, UUID id) {}

    private String encodeCursor(Order order) {
        String raw = order.getCreatedAt().toInstant().toEpochMilli() + ":" + order.getId();
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(raw.getBytes(StandardCharsets.UTF_8));
    }

    private CursorValues decodeCursor(String cursor) {
        try {
            String raw = new String(Base64.getUrlDecoder().decode(cursor), StandardCharsets.UTF_8);
            int colon = raw.indexOf(':');
            long millis = Long.parseLong(raw.substring(0, colon));
            UUID id = UUID.fromString(raw.substring(colon + 1));
            return new CursorValues(
                    OffsetDateTime.ofInstant(Instant.ofEpochMilli(millis), ZoneOffset.UTC), id);
        } catch (Exception e) {
            throw new AppException(ErrorCode.VALIDATION_ERROR, "Invalid cursor");
        }
    }
}
