package com.syncly.synclyapisource.common.filter;

import com.syncly.synclyapisource.common.config.RateLimitProperties;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.data.redis.core.ReactiveValueOperations;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class RateLimitFilterTest {

    @Mock private ReactiveStringRedisTemplate               redisTemplate;
    @Mock private ReactiveValueOperations<String, String>   valueOps;
    @Spy  private RateLimitProperties                       properties = new RateLimitProperties();

    private RateLimitFilter filter;
    private WebFilterChain  chain;

    @BeforeEach
    void setUp() {
        filter = new RateLimitFilter(redisTemplate, properties);
        chain  = mock(WebFilterChain.class);
        lenient().when(chain.filter(any())).thenReturn(Mono.empty());
        lenient().when(redisTemplate.opsForValue()).thenReturn(valueOps);
    }

    // ── request allowed ───────────────────────────────────────────────────────

    @Test
    void filter_firstRequest_setsExpiryAndAllowsThrough() {
        when(valueOps.increment(anyString())).thenReturn(Mono.just(1L));
        when(redisTemplate.expire(anyString(), any(Duration.class))).thenReturn(Mono.just(true));

        var exchange = exchange("/api/v1/products");
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        verify(chain).filter(exchange);
        verify(redisTemplate).expire(anyString(), any(Duration.class));
        assertThat(exchange.getResponse().getHeaders().getFirst("X-RateLimit-Limit")).isEqualTo("300");
        assertThat(exchange.getResponse().getHeaders().getFirst("X-RateLimit-Remaining")).isEqualTo("299");
    }

    @Test
    void filter_subsequentRequest_doesNotResetExpiry() {
        when(valueOps.increment(anyString())).thenReturn(Mono.just(50L));

        var exchange = exchange("/api/v1/orders");
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        verify(chain).filter(exchange);
        verify(redisTemplate, never()).expire(anyString(), any());
        assertThat(exchange.getResponse().getHeaders().getFirst("X-RateLimit-Remaining")).isEqualTo("250");
    }

    // ── rate limit exceeded ───────────────────────────────────────────────────

    @Test
    void filter_overApiLimit_returns429WithRetryAfter() {
        when(valueOps.increment(anyString())).thenReturn(Mono.just(301L)); // over 300 limit

        var exchange = exchange("/api/v1/orders");
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        verify(chain, never()).filter(any());
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(exchange.getResponse().getHeaders().getFirst("Retry-After")).isEqualTo("60");
        assertThat(exchange.getResponse().getHeaders().getFirst("X-RateLimit-Remaining")).isEqualTo("0");
    }

    @Test
    void filter_overAuthLimit_returns429() {
        // Auth tier: limit=10, any path starting with /api/v1/auth/
        when(valueOps.increment(anyString())).thenReturn(Mono.just(11L)); // over limit of 10

        var exchange = exchange("/api/v1/auth/login");
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        verify(chain, never()).filter(any());
        assertThat(exchange.getResponse().getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
        assertThat(exchange.getResponse().getHeaders().getFirst("X-RateLimit-Limit")).isEqualTo("10");
    }

    // ── tier selection ────────────────────────────────────────────────────────

    @Test
    void filter_authPath_usesAuthTierLimit() {
        when(valueOps.increment(anyString())).thenReturn(Mono.just(1L));
        when(redisTemplate.expire(anyString(), any(Duration.class))).thenReturn(Mono.just(true));

        var exchange = exchange("/api/v1/auth/register");
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        // Auth limit is 10; remaining = 10 - 1 = 9
        assertThat(exchange.getResponse().getHeaders().getFirst("X-RateLimit-Limit")).isEqualTo("10");
        assertThat(exchange.getResponse().getHeaders().getFirst("X-RateLimit-Remaining")).isEqualTo("9");
    }

    @Test
    void filter_webhookPath_usesWebhookTierLimit() {
        when(valueOps.increment(anyString())).thenReturn(Mono.just(1L));
        when(redisTemplate.expire(anyString(), any(Duration.class))).thenReturn(Mono.just(true));

        var exchange = exchange("/api/v1/webhooks/shopee");
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        assertThat(exchange.getResponse().getHeaders().getFirst("X-RateLimit-Limit")).isEqualTo("100");
    }

    // ── fail-open on Redis error ──────────────────────────────────────────────

    @Test
    void filter_whenRedisThrows_failsOpenAndAllowsRequest() {
        when(valueOps.increment(anyString())).thenReturn(Mono.error(new RuntimeException("Redis down")));

        var exchange = exchange("/api/v1/products");
        StepVerifier.create(filter.filter(exchange, chain)).verifyComplete();

        // Request must go through even when Redis is unavailable
        verify(chain).filter(exchange);
    }

    // ── helper ────────────────────────────────────────────────────────────────

    private MockServerWebExchange exchange(String path) {
        return MockServerWebExchange.from(
                MockServerHttpRequest.get(path)
                        .remoteAddress(new java.net.InetSocketAddress("127.0.0.1", 9000))
                        .build());
    }
}
