package com.syncly.synclyapisource.common.filter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;
import reactor.util.context.Context;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RequestIdFilterTest {

    private RequestIdFilter filter;

    @BeforeEach
    void setUp() {
        filter = new RequestIdFilter();
    }

    @Test
    void filter_withNoHeader_generatesNewUuidAndSetsResponseHeader() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/test").build());

        WebFilterChain chain = mock(WebFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

        String responseId = exchange.getResponse().getHeaders().getFirst(RequestIdFilter.REQUEST_ID_HEADER);
        assertThat(responseId).isNotNull().isNotBlank();
        // should be a valid UUID
        assertThat(responseId).matches("[0-9a-f\\-]{36}");
    }

    @Test
    void filter_withExistingHeader_reusesThatIdInResponseAndContext() {
        String clientId = "my-trace-id-abc123";
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/test")
                        .header(RequestIdFilter.REQUEST_ID_HEADER, clientId)
                        .build());

        AtomicReference<String> capturedId = new AtomicReference<>();
        WebFilterChain chain = exch ->
                Mono.deferContextual(ctx -> {
                    capturedId.set(ctx.getOrDefault(RequestIdFilter.REQUEST_ID_CTX_KEY, null));
                    return Mono.empty();
                });

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

        assertThat(exchange.getResponse().getHeaders().getFirst(RequestIdFilter.REQUEST_ID_HEADER))
                .isEqualTo(clientId);
        assertThat(capturedId.get()).isEqualTo(clientId);
    }

    @Test
    void filter_withBlankHeader_generatesNewId() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/test")
                        .header(RequestIdFilter.REQUEST_ID_HEADER, "   ")
                        .build());

        WebFilterChain chain = mock(WebFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

        String responseId = exchange.getResponse().getHeaders().getFirst(RequestIdFilter.REQUEST_ID_HEADER);
        assertThat(responseId).isNotBlank().doesNotContain(" ");
    }

    @Test
    void filter_requestIdStoredInReactorContext() {
        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/test").build());

        AtomicReference<String> contextId = new AtomicReference<>();
        WebFilterChain chain = exch ->
                Mono.deferContextual(ctx -> {
                    contextId.set(ctx.getOrDefault(RequestIdFilter.REQUEST_ID_CTX_KEY, null));
                    return Mono.empty();
                });

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

        String responseId = exchange.getResponse().getHeaders().getFirst(RequestIdFilter.REQUEST_ID_HEADER);
        assertThat(contextId.get()).isNotNull().isEqualTo(responseId);
    }
}
