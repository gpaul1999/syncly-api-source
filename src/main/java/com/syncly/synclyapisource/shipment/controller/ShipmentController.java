package com.syncly.synclyapisource.shipment.controller;

import com.syncly.synclyapisource.common.response.ApiResponse;
import com.syncly.synclyapisource.shipment.dto.CreateShipmentRequest;
import com.syncly.synclyapisource.shipment.dto.ShipmentResponse;
import com.syncly.synclyapisource.shipment.dto.TrackingResponse;
import com.syncly.synclyapisource.shipment.service.ShipmentService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Mono;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/shipments")
@RequiredArgsConstructor
public class ShipmentController {

    private final ShipmentService shipmentService;

    @PostMapping
    public Mono<ResponseEntity<ApiResponse<ShipmentResponse>>> create(
            @Valid @RequestBody CreateShipmentRequest request, Authentication auth) {
        return shipmentService.createShipment(userId(auth), request)
                .map(s -> ResponseEntity.status(HttpStatus.CREATED).body(ApiResponse.success(s)));
    }

    @GetMapping
    public Mono<ResponseEntity<ApiResponse<List<ShipmentResponse>>>> list(Authentication auth) {
        return shipmentService.listShipments(userId(auth))
                .collectList()
                .map(list -> ResponseEntity.ok(ApiResponse.success(list)));
    }

    @GetMapping("/{id}")
    public Mono<ResponseEntity<ApiResponse<ShipmentResponse>>> get(
            @PathVariable UUID id, Authentication auth) {
        return shipmentService.getShipment(id, userId(auth))
                .map(s -> ResponseEntity.ok(ApiResponse.success(s)));
    }

    @GetMapping("/by-order/{orderId}")
    public Mono<ResponseEntity<ApiResponse<ShipmentResponse>>> getByOrder(
            @PathVariable UUID orderId, Authentication auth) {
        return shipmentService.getShipmentByOrder(orderId, userId(auth))
                .map(s -> ResponseEntity.ok(ApiResponse.success(s)));
    }

    @PostMapping("/{id}/sync")
    public Mono<ResponseEntity<ApiResponse<ShipmentResponse>>> syncTracking(
            @PathVariable UUID id, Authentication auth) {
        return shipmentService.syncTracking(id, userId(auth))
                .map(s -> ResponseEntity.ok(ApiResponse.success(s)));
    }

    @PostMapping("/{id}/cancel")
    public Mono<ResponseEntity<ApiResponse<ShipmentResponse>>> cancel(
            @PathVariable UUID id, Authentication auth) {
        return shipmentService.cancelShipment(id, userId(auth))
                .map(s -> ResponseEntity.ok(ApiResponse.success(s)));
    }

    @GetMapping("/{id}/label")
    public Mono<ResponseEntity<ApiResponse<String>>> label(
            @PathVariable UUID id, Authentication auth) {
        return shipmentService.getLabelUrl(id, userId(auth))
                .map(url -> ResponseEntity.ok(ApiResponse.success(url)));
    }

    private UUID userId(Authentication auth) {
        return UUID.fromString(auth.getName());
    }
}
