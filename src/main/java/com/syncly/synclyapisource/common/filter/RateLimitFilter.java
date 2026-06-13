package com.syncly.synclyapisource.common.filter;

import com.syncly.synclyapisource.common.config.RateLimitProperties;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
@RequiredArgsConstructor
@Slf4j
public class RateLimitFilter implements WebFilter {

    private static final String BODY = """
            {"error":{"code":"RATE_LIMIT_EXCEEDED","message":"Too many requests, please slow down"}}""";

    private final ReactiveStringRedisTemplate redisTemplate;
    private final RateLimitProperties properties;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        String path = exchange.getRequest().getPath().value();
        String ip = clientIp(exchange);
        RateLimitProperties.TierConfig tier = tier(path);
        String tierName = tierName(path);

        long windowBucket = System.currentTimeMillis() / 1000 / tier.getWindowSeconds();
        String key = "rl:" + tierName + ":" + ip + ":" + windowBucket;

        Mono<Long> countMono = redisTemplate.opsForValue().increment(key)
                .flatMap(count -> {
                    if (count == 1L) {
                        return redisTemplate.expire(key, Duration.ofSeconds(tier.getWindowSeconds() * 2L))
                                .thenReturn(count);
                    }
                    return Mono.just(count);
                })
                .onErrorResume(e -> {
                    // Redis unavailable — fail open, let request through with count 0
                    log.warn("Rate limit check failed (fail-open) for {}: {}", ip, e.toString());
                    return Mono.just(0L);
                });

        return countMono.flatMap(count -> {
            long remaining = Math.max(0, tier.getMaxRequests() - count);
            try {
                exchange.getResponse().getHeaders()
                        .set("X-RateLimit-Limit", String.valueOf(tier.getMaxRequests()));
                exchange.getResponse().getHeaders()
                        .set("X-RateLimit-Remaining", String.valueOf(remaining));
            } catch (UnsupportedOperationException ignored) {
                // headers already committed (Spring WebFlux 7 behaviour)
            }

            if (count > tier.getMaxRequests()) {
                try {
                    exchange.getResponse().getHeaders()
                            .set("Retry-After", String.valueOf(tier.getWindowSeconds()));
                } catch (UnsupportedOperationException ignored) {}
                return reject(exchange);
            }
            return chain.filter(exchange);
        });
    }

    private String tierName(String path) {
        if (path.startsWith("/api/v1/auth/")) return "auth";
        if (path.startsWith("/api/v1/webhooks/")) return "webhook";
        return "api";
    }

    private RateLimitProperties.TierConfig tier(String path) {
        if (path.startsWith("/api/v1/auth/")) return properties.getAuth();
        if (path.startsWith("/api/v1/webhooks/")) return properties.getWebhook();
        return properties.getApi();
    }

    private String clientIp(ServerWebExchange exchange) {
        String xff = exchange.getRequest().getHeaders().getFirst("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        var addr = exchange.getRequest().getRemoteAddress();
        return addr != null ? addr.getAddress().getHostAddress() : "unknown";
    }

    private Mono<Void> reject(ServerWebExchange exchange) {
        exchange.getResponse().setStatusCode(HttpStatus.TOO_MANY_REQUESTS);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] bytes = BODY.getBytes(StandardCharsets.UTF_8);
        DataBuffer buf = exchange.getResponse().bufferFactory().wrap(bytes);
        return exchange.getResponse().writeWith(Mono.just(buf));
    }
}
