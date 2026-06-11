package com.syncly.synclyapisource.common.filter;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.syncly.synclyapisource.auth.security.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.reactivestreams.Publisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.http.server.reactive.ServerHttpResponseDecorator;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Base64;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 3)
@RequiredArgsConstructor
@Slf4j
public class IdempotencyFilter implements WebFilter {

    private static final String HEADER_KEY     = "Idempotency-Key";
    private static final String HEADER_REPLAYED = "Idempotency-Replayed";
    private static final int    MAX_KEY_LENGTH  = 128;

    private static final String CONFLICT_BODY = """
            {"error":{"code":"IDEMPOTENCY_CONFLICT","message":"A request with this Idempotency-Key is already in progress"}}""";

    private final ReactiveStringRedisTemplate redisTemplate;
    private final JwtUtil jwtUtil;
    private final ObjectMapper objectMapper;

    @Value("${app.idempotency.ttl-hours:24}")
    private int ttlHours;

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        if (!isApplicable(exchange)) {
            return chain.filter(exchange);
        }

        String idempotencyKey = exchange.getRequest().getHeaders().getFirst(HEADER_KEY);
        if (idempotencyKey == null || idempotencyKey.isBlank() || idempotencyKey.length() > MAX_KEY_LENGTH) {
            return chain.filter(exchange);
        }

        String userId = extractUserId(exchange);
        if (userId == null) {
            return chain.filter(exchange);
        }

        String redisKey = "idempotency:" + userId + ":" + idempotencyKey;

        return redisTemplate.opsForValue().get(redisKey)
                .flatMap(json -> replayOrConflict(exchange, json))
                .switchIfEmpty(Mono.defer(() -> processNew(exchange, chain, redisKey)))
                .onErrorResume(e -> {
                    log.warn("Idempotency check failed (fail-open): {}", e.getMessage());
                    return chain.filter(exchange);
                });
    }

    // ── Helpers ───────────────────────────────────────────────────────────────

    private boolean isApplicable(ServerWebExchange exchange) {
        if (exchange.getRequest().getMethod() != HttpMethod.POST) return false;
        String path = exchange.getRequest().getPath().value();
        return path.startsWith("/api/v1/")
                && !path.startsWith("/api/v1/auth/")
                && !path.startsWith("/api/v1/webhooks/");
    }

    private String extractUserId(ServerWebExchange exchange) {
        try {
            String header = exchange.getRequest().getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
            if (header == null || !header.startsWith("Bearer ")) return null;
            return jwtUtil.validateAccessToken(header.substring(7));
        } catch (Exception e) {
            return null;
        }
    }

    private Mono<Void> replayOrConflict(ServerWebExchange exchange, String json) {
        try {
            IdempotencyRecord record = objectMapper.readValue(json, IdempotencyRecord.class);
            if ("IN_PROGRESS".equals(record.status())) {
                return writeConflict(exchange);
            }
            // COMPLETED — replay cached response
            exchange.getResponse().setStatusCode(HttpStatus.valueOf(record.httpStatus()));
            if (record.contentType() != null) {
                exchange.getResponse().getHeaders()
                        .setContentType(MediaType.parseMediaType(record.contentType()));
            }
            exchange.getResponse().getHeaders().set(HEADER_REPLAYED, "true");
            byte[] body = Base64.getDecoder().decode(record.body());
            DataBuffer buf = exchange.getResponse().bufferFactory().wrap(body);
            return exchange.getResponse().writeWith(Mono.just(buf));
        } catch (Exception e) {
            log.warn("Failed to replay idempotency record: {}", e.getMessage());
            return Mono.empty(); // fall through to processNew
        }
    }

    private Mono<Void> processNew(ServerWebExchange exchange, WebFilterChain chain, String redisKey) {
        Duration ttl = Duration.ofHours(ttlHours);

        return storeRecord(redisKey, new IdempotencyRecord("IN_PROGRESS", 0, null, null), ttl)
                .flatMap(set -> {
                    if (!set) {
                        // Race: another thread just set it — re-check
                        return redisTemplate.opsForValue().get(redisKey)
                                .flatMap(json -> replayOrConflict(exchange, json))
                                .switchIfEmpty(chain.filter(exchange));
                    }

                    CapturingResponse capturing = new CapturingResponse(exchange.getResponse());
                    ServerWebExchange mutated = exchange.mutate().response(capturing).build();

                    return chain.filter(mutated)
                            .then(Mono.defer(() -> {
                                int status = capturing.getStatusCode() != null
                                        ? capturing.getStatusCode().value() : 200;
                                String ct = capturing.getHeaders().getContentType() != null
                                        ? capturing.getHeaders().getContentType().toString()
                                        : MediaType.APPLICATION_JSON_VALUE;
                                String body = Base64.getEncoder()
                                        .encodeToString(capturing.getCapturedBody());
                                return storeRecord(redisKey,
                                        new IdempotencyRecord("COMPLETED", status, ct, body), ttl);
                            }))
                            .then();
                });
    }

    private Mono<Boolean> storeRecord(String key, IdempotencyRecord record, Duration ttl) {
        try {
            String json = objectMapper.writeValueAsString(record);
            if ("IN_PROGRESS".equals(record.status())) {
                return redisTemplate.opsForValue().setIfAbsent(key, json, ttl);
            }
            return redisTemplate.opsForValue().set(key, json, ttl).thenReturn(true);
        } catch (Exception e) {
            return Mono.just(false);
        }
    }

    private Mono<Void> writeConflict(ServerWebExchange exchange) {
        exchange.getResponse().setStatusCode(HttpStatus.CONFLICT);
        exchange.getResponse().getHeaders().setContentType(MediaType.APPLICATION_JSON);
        byte[] bytes = CONFLICT_BODY.getBytes(StandardCharsets.UTF_8);
        DataBuffer buf = exchange.getResponse().bufferFactory().wrap(bytes);
        return exchange.getResponse().writeWith(Mono.just(buf));
    }

    // ── Inner types ───────────────────────────────────────────────────────────

    private record IdempotencyRecord(String status, int httpStatus, String contentType, String body) {}

    private static class CapturingResponse extends ServerHttpResponseDecorator {

        private final ByteArrayOutputStream capture = new ByteArrayOutputStream();

        CapturingResponse(ServerHttpResponse delegate) {
            super(delegate);
        }

        byte[] getCapturedBody() {
            return capture.toByteArray();
        }

        @Override
        public Mono<Void> writeWith(Publisher<? extends DataBuffer> body) {
            return DataBufferUtils.join(body)
                    .flatMap(dataBuffer -> {
                        byte[] bytes = new byte[dataBuffer.readableByteCount()];
                        dataBuffer.read(bytes);
                        DataBufferUtils.release(dataBuffer);
                        capture.write(bytes, 0, bytes.length);
                        return super.writeWith(Mono.just(bufferFactory().wrap(bytes)));
                    });
        }
    }
}
