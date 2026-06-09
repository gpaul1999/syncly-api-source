package com.syncly.synclyapisource.common.util;

import com.syncly.synclyapisource.common.filter.RequestIdFilter;
import reactor.core.publisher.Mono;

/**
 * Reads the current request ID from the Reactor Context.
 *
 * Usage in service layer:
 *   RequestIdHolder.get().flatMap(requestId -> {
 *       log.info("[{}] doing something", requestId);
 *       return doSomething();
 *   });
 *
 * Or inline:
 *   Mono.deferContextual(ctx -> {
 *       String reqId = ctx.getOrDefault(RequestIdFilter.REQUEST_ID_CTX_KEY, "-");
 *       ...
 *   });
 */
public final class RequestIdHolder {

    private RequestIdHolder() {}

    public static Mono<String> get() {
        return Mono.deferContextual(ctx ->
                Mono.just(ctx.getOrDefault(RequestIdFilter.REQUEST_ID_CTX_KEY, "-")));
    }
}
