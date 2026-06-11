package com.syncly.synclyapisource.shipment.scheduler;

import com.syncly.synclyapisource.shipment.service.ShipmentService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@Slf4j
public class ShipmentTrackingScheduler {

    private final ShipmentService shipmentService;

    /**
     * Polls carrier APIs every 30 minutes for all active shipments.
     * Complements webhook-based updates — catches missed events during downtime
     * or for carriers that don't support webhooks reliably.
     */
    @Scheduled(fixedDelay = 1_800_000, initialDelay = 60_000)
    public void syncActiveShipments() {
        log.debug("Shipment tracking scheduler: polling active shipments");
        shipmentService.syncAllActiveShipments()
                .doOnSuccess(v -> log.debug("Shipment tracking poll complete"))
                .doOnError(e -> log.error("Shipment tracking poll failed: {}", e.getMessage()))
                .subscribe();
    }
}
