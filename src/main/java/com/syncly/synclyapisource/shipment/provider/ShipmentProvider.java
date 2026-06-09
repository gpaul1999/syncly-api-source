package com.syncly.synclyapisource.shipment.provider;

import com.syncly.synclyapisource.shipment.dto.ShipmentCreationResult;
import com.syncly.synclyapisource.shipment.dto.ShipmentOrder;
import com.syncly.synclyapisource.shipment.dto.TrackingResponse;
import com.syncly.synclyapisource.shipment.enums.ShipmentCarrier;
import reactor.core.publisher.Mono;

public interface ShipmentProvider {

    ShipmentCarrier getCarrier();

    Mono<ShipmentCreationResult> createShipment(ShipmentOrder order);

    Mono<TrackingResponse> getTracking(String trackingCode);

    Mono<String> getLabelUrl(String trackingCode);

    Mono<Void> cancelShipment(String trackingCode);
}
