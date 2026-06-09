package com.syncly.synclyapisource.auth.security;

import com.syncly.synclyapisource.auth.entity.User;
import com.syncly.synclyapisource.auth.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.ReactiveSecurityContextHolder;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.server.WebFilterChain;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.OffsetDateTime;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class JwtAuthFilterTest {

    @Mock private UserRepository userRepository;

    private JwtUtil      jwtUtil;
    private JwtAuthFilter filter;

    private final UUID   userId = UUID.randomUUID();
    private final String ACCESS_SECRET  = "syncly-access-secret-for-unit-tests-32c";
    private final String REFRESH_SECRET = "syncly-refresh-secret-for-unit-tests-32c";

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil(ACCESS_SECRET, REFRESH_SECRET);
        ReflectionTestUtils.setField(jwtUtil, "accessExpiresIn",  3600L);
        ReflectionTestUtils.setField(jwtUtil, "refreshExpiresIn", 86400L);
        filter = new JwtAuthFilter(jwtUtil, userRepository);
    }

    @Test
    void filter_withValidToken_setsAuthenticationPrincipalToUserId() {
        String token = jwtUtil.generateAccessToken(userId.toString());
        User user = activeUser(userId);

        when(userRepository.findById(userId)).thenReturn(Mono.just(user));

        AtomicReference<Authentication> captured = new AtomicReference<>();
        WebFilterChain chain = exchange ->
                ReactiveSecurityContextHolder.getContext()
                        .doOnNext(ctx -> captured.set(ctx.getAuthentication()))
                        .then(Mono.empty());

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/test")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .build());

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

        assertThat(captured.get()).isNotNull();
        assertThat(captured.get().getName()).isEqualTo(userId.toString());
    }

    @Test
    void filter_withNoAuthorizationHeader_proceedsWithoutAuthentication() {
        WebFilterChain chain = mock(WebFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/test").build());

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

        verifyNoInteractions(userRepository);
        verify(chain).filter(exchange);
    }

    @Test
    void filter_withInvalidToken_proceedsWithoutAuthentication() {
        WebFilterChain chain = mock(WebFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/test")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.token.here")
                        .build());

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

        verify(chain).filter(exchange);
    }

    @Test
    void filter_withDeletedUser_proceedsWithoutAuthentication() {
        String token = jwtUtil.generateAccessToken(userId.toString());
        User deleted = activeUser(userId);
        deleted.setDeletedAt(OffsetDateTime.now());

        when(userRepository.findById(userId)).thenReturn(Mono.just(deleted));

        WebFilterChain chain = mock(WebFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/test")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .build());

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

        verify(chain).filter(exchange);
    }

    @Test
    void filter_withUserNotFound_proceedsWithoutAuthentication() {
        String token = jwtUtil.generateAccessToken(userId.toString());
        when(userRepository.findById(userId)).thenReturn(Mono.empty());

        WebFilterChain chain = mock(WebFilterChain.class);
        when(chain.filter(any())).thenReturn(Mono.empty());

        MockServerWebExchange exchange = MockServerWebExchange.from(
                MockServerHttpRequest.get("/api/test")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                        .build());

        StepVerifier.create(filter.filter(exchange, chain))
                .verifyComplete();

        verify(chain).filter(exchange);
    }

    private User activeUser(UUID id) {
        return User.builder()
                .id(id)
                .email("user@example.com")
                .passwordHash("hashed")
                .plan("free")
                .build();
    }
}
