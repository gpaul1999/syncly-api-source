package com.syncly.synclyapisource.common.config;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties("app.rate-limit")
@Data
public class RateLimitProperties {

    private TierConfig auth    = new TierConfig(10, 60);
    private TierConfig api     = new TierConfig(300, 60);
    private TierConfig webhook = new TierConfig(100, 60);

    @Data
    @AllArgsConstructor
    @NoArgsConstructor
    public static class TierConfig {
        private int maxRequests;
        private int windowSeconds;
    }
}
