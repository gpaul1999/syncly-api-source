package com.syncly.synclyapisource.shipment.service;

import com.syncly.synclyapisource.shipment.dto.CreateShipmentRequest;
import com.syncly.synclyapisource.shipment.dto.ShipmentResponse;
import com.syncly.synclyapisource.shipment.dto.TrackingResponse;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface ShipmentService {

    Mono<ShipmentResponse> createShipment(UUID userId, CreateShipmentRequest request);

    Mono<ShipmentResponse> getShipment(UUID shipmentId, UUID userId);

    Mono<ShipmentResponse> getShipmentByOrder(UUID orderId, UUID userId);

    Flux<ShipmentResponse> listShipments(UUID userId);

    Mono<ShipmentResponse> syncTracking(UUID shipmentId, UUID userId);

    Mono<ShipmentResponse> cancelShipment(UUID shipmentId, UUID userId);

    Mono<String> getLabelUrl(UUID shipmentId, UUID userId);

    Mono<Void> applyCarrierStatus(String carrier, String trackingCode, String rawCarrierStatus, String source);

    Mono<Void> syncAllActiveShipments();
}
