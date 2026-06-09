package com.syncly.synclyapisource.common.filter;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.server.reactive.ServerHttpRequest;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.WebFilter;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;

/**
 * Logs every request: method, path, status, duration, and request ID.
 * Runs just after RequestIdFilter so the request ID is already in context.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 1)
@Slf4j
public class AccessLogFilter implements WebFilter {

    @Override
    public Mono<Void> filter(ServerWebExchange exchange, WebFilterChain chain) {
        long startMs = System.currentTimeMillis();
        ServerHttpRequest request = exchange.getRequest();
        String method = request.getMethod().name();
        String path   = request.getPath().value();

        return Mono.deferContextual(ctx -> {
            String requestId = ctx.getOrDefault(RequestIdFilter.REQUEST_ID_CTX_KEY, "-");

            return chain.filter(exchange)
                    .doFinally(signal -> {
                        long duration = System.currentTimeMillis() - startMs;
                        int  status   = exchange.getResponse().getStatusCode() != null
                                ? exchange.getResponse().getStatusCode().value() : 0;
                        log.info("[{}] {} {} -> {} ({}ms)", requestId, method, path, status, duration);
                    });
        });
    }
}
