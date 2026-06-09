package com.syncly.synclyapisource.order.service.impl;

import com.syncly.synclyapisource.common.exception.AppException;
import com.syncly.synclyapisource.common.exception.ErrorCode;
import com.syncly.synclyapisource.order.dto.OrderItemResponse;
import com.syncly.synclyapisource.order.dto.OrderListFilter;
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

import java.time.OffsetDateTime;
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
    public Flux<OrderResponse> getOrders(UUID userId, OrderListFilter filter) {
        return shopRepository.findByUserIdAndDeletedAtIsNull(userId)
                .map(shop -> shop.getId())
                .collectList()
                .flatMapMany(shopIds -> {
                    if (shopIds.isEmpty()) return Flux.empty();
                    UUID[] ids = shopIds.toArray(new UUID[0]);
                    int limit = filter.getSafeLimit();

                    boolean hasStatus = filter.getStatus() != null && !filter.getStatus().isBlank();
                    boolean hasDateRange = filter.getFrom() != null && filter.getTo() != null;

                    Flux<Order> orders;
                    if (hasStatus && hasDateRange) {
                        orders = orderRepository.findByShopIdInAndStatusAndDateRangeOrderByCreatedAt(
                                ids, filter.getStatus(), filter.getFrom(), filter.getTo(), limit);
                    } else if (hasStatus) {
                        orders = orderRepository.findByShopIdInAndStatusOrderByCreatedAt(
                                ids, filter.getStatus(), limit);
                    } else if (hasDateRange) {
                        orders = orderRepository.findByShopIdInAndDateRangeOrderByCreatedAt(
                                ids, filter.getFrom(), filter.getTo(), limit);
                    } else {
                        orders = orderRepository.findByShopIdInOrderByCreatedAtDesc(shopIds)
                                .take(limit);
                    }
                    return orders;
                })
                .collectList()
                .flatMapMany(orders -> enrichWithItems(orders));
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

    private Flux<OrderResponse> enrichWithItems(List<Order> orders) {
        if (orders.isEmpty()) return Flux.empty();

        List<UUID> orderIds = orders.stream().map(Order::getId).collect(Collectors.toList());

        return orderItemRepository.findByOrderIdIn(orderIds)
                .collectMultimap(item -> item.getOrderId())
                .flatMapMany(itemsByOrderId -> Flux.fromIterable(orders)
                        .map(order -> {
                            List<OrderItemResponse> items = itemsByOrderId
                                    .getOrDefault(order.getId(), List.of())
                                    .stream()
                                    .map(OrderItemResponse::from)
                                    .collect(Collectors.toList());
                            return OrderResponse.from(order, items);
                        }));
    }
}
