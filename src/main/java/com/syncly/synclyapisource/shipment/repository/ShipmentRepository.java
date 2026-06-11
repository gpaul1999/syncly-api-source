package com.syncly.synclyapisource.shipment.repository;

import com.syncly.synclyapisource.shipment.entity.Shipment;
import org.springframework.data.r2dbc.repository.Query;
import org.springframework.data.repository.reactive.ReactiveCrudRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.util.UUID;

public interface ShipmentRepository extends ReactiveCrudRepository<Shipment, UUID> {

    Mono<Shipment> findByOrderIdAndDeletedAtIsNull(UUID orderId);

    Mono<Shipment> findByIdAndDeletedAtIsNull(UUID id);

    Mono<Shipment> findByCarrierAndTrackingCodeAndDeletedAtIsNull(String carrier, String trackingCode);

    @Query("SELECT * FROM shipments WHERE shop_id = ANY(:shopIds) AND deleted_at IS NULL ORDER BY created_at DESC")
    Flux<Shipment> findByShopIdInAndDeletedAtIsNull(UUID[] shopIds);

    @Query("SELECT * FROM shipments WHERE status = ANY(:statuses) AND deleted_at IS NULL")
    Flux<Shipment> findByStatusInAndDeletedAtIsNull(String[] statuses);
}
