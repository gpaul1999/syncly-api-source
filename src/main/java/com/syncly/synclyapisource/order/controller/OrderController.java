package com.syncly.synclyapisource.order.controller;

import com.syncly.synclyapisource.common.response.ApiResponse;
import com.syncly.synclyapisource.order.dto.OrderListFilter;
import com.syncly.synclyapisource.order.dto.OrderResponse;
import com.syncly.synclyapisource.order.service.OrderQueryService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderQueryService orderQueryService;

    /**
     * GET /api/v1/orders
     * Optional query params: status, from, to, limit
     */
    @GetMapping
    public Mono<ResponseEntity<ApiResponse<List<OrderResponse>>>> listOrders(
            OrderListFilter filter,
            Authentication auth) {

        UUID userId = UUID.fromString(auth.getName());
        return orderQueryService.getOrders(userId, filter)
                .collectList()
                .map(orders -> ResponseEntity.ok(ApiResponse.success(orders)));
    }

    /**
     * GET /api/v1/orders/{id}
     */
    @GetMapping("/{id}")
    public Mono<ResponseEntity<ApiResponse<OrderResponse>>> getOrder(
            @PathVariable UUID id,
            Authentication auth) {

        UUID userId = UUID.fromString(auth.getName());
        return orderQueryService.getOrder(id, userId)
                .map(order -> ResponseEntity.ok(ApiResponse.success(order)));
    }
}
