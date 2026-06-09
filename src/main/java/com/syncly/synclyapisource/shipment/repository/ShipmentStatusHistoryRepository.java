package com.syncly.synclyapisource.shipment.repository;

import com.syncly.synclyapisource.shipment.entity.ShipmentStatusHistory;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;

import java.util.UUID;

public interface ShipmentStatusHistoryRepository extends ReactiveCrudRepository<ShipmentStatusHistory, UUID> {

    Flux<ShipmentStatusHistory> findByShipmentIdOrderByCreatedAtDesc(UUID shipmentId);
}
