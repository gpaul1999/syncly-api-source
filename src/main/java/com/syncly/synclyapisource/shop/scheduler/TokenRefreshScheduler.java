package com.syncly.synclyapisource.shop.scheduler;

import com.syncly.synclyapisource.shop.repository.ShopRepository;
import com.syncly.synclyapisource.shop.service.ShopService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

import java.time.OffsetDateTime;

@Component
@RequiredArgsConstructor
@Slf4j
public class TokenRefreshScheduler {

    private final ShopRepository shopRepository;
    private final ShopService shopService;

    /**
     * Every 5 minutes, find shops whose token expires within the next 30 minutes
     * and proactively refresh them so sellers are never disconnected mid-session.
     */
    @Scheduled(fixedDelay = 300_000)
    public void refreshExpiringTokens() {
        OffsetDateTime threshold = OffsetDateTime.now().plusMinutes(30);

        shopRepository.findByStatusAndTokenExpiresAtBefore("ACTIVE", threshold)
                .flatMap(shop -> shopService.refreshShopToken(shop.getId())
                        .doOnSuccess(v -> log.info("Refreshed token for shop {}", shop.getId()))
                        .onErrorResume(e -> {
                            log.error("Failed to refresh token for shop {}: {}", shop.getId(), e.getMessage());
                            return Mono.empty();
                        }))
                .subscribe();
    }
}
