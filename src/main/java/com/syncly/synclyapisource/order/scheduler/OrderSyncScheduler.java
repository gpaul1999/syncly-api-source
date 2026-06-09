package com.syncly.synclyapisource.order.scheduler;

import com.syncly.synclyapisource.order.service.OrderSyncService;
import com.syncly.synclyapisource.shop.repository.ShopRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;

@Component
@RequiredArgsConstructor
@Slf4j
public class OrderSyncScheduler {

    private final ShopRepository shopRepository;
    private final OrderSyncService orderSyncService;

    /**
     * Polling sync: runs every 15 minutes.
     * Syncs orders created/updated in the last 20 minutes (with slight overlap
     * to avoid gaps at the boundary).
     */
    @Scheduled(fixedDelay = 900_000)
    public void pollOrders() {
        OffsetDateTime to = OffsetDateTime.now();
        OffsetDateTime from = to.minusMinutes(20);
        log.debug("Order poll sync: {} → {}", from, to);
        runSync(from, to);
    }

    /**
     * Full sync: runs every day at 02:00 AM.
     * Catches any orders missed by webhooks or polling (e.g. during downtime).
     */
    @Scheduled(cron = "0 0 2 * * *")
    public void fullDailySync() {
        OffsetDateTime to = OffsetDateTime.now();
        OffsetDateTime from = to.minusHours(25); // slight buffer beyond 24 h
        log.info("Full daily order sync: {} → {}", from, to);
        runSync(from, to);
    }

    private void runSync(OffsetDateTime from, OffsetDateTime to) {
        shopRepository.findByStatusAndDeletedAtIsNull("ACTIVE")
                .flatMap(shop -> orderSyncService.syncOrdersInRange(shop.getId(), from, to)
                        .doOnSuccess(v -> log.debug("Synced orders for shop {}", shop.getId()))
                        .onErrorResume(e -> {
                            log.error("Order sync failed for shop {}: {}", shop.getId(), e.getMessage());
                            return Mono.empty();
                        }))
                .subscribe();
    }
}
