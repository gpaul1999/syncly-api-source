package com.syncly.synclyapisource.auth.security;

import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.assertj.core.api.Assertions.*;

class JwtUtilTest {

    private static final String ACCESS_SECRET  = "syncly-access-secret-for-unit-tests-32c";
    private static final String REFRESH_SECRET = "syncly-refresh-secret-for-unit-tests-32c";

    private JwtUtil jwtUtil;

    @BeforeEach
    void setUp() {
        jwtUtil = new JwtUtil(ACCESS_SECRET, REFRESH_SECRET);
        ReflectionTestUtils.setField(jwtUtil, "accessExpiresIn",  3600L);
        ReflectionTestUtils.setField(jwtUtil, "refreshExpiresIn", 86400L);
    }

    @Test
    void generateAccessToken_thenValidate_returnsSubject() {
        String userId = UUID.randomUUID().toString();
        String token  = jwtUtil.generateAccessToken(userId);

        assertThat(jwtUtil.validateAccessToken(token)).isEqualTo(userId);
    }

    @Test
    void generateRefreshToken_thenValidate_returnsSubject() {
        String userId = UUID.randomUUID().toString();
        String token  = jwtUtil.generateRefreshToken(userId);

        assertThat(jwtUtil.validateRefreshToken(token)).isEqualTo(userId);
    }

    @Test
    void validateAccessToken_withRefreshToken_throwsJwtException() {
        String token = jwtUtil.generateRefreshToken(UUID.randomUUID().toString());

        assertThatThrownBy(() -> jwtUtil.validateAccessToken(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void validateRefreshToken_withAccessToken_throwsJwtException() {
        String token = jwtUtil.generateAccessToken(UUID.randomUUID().toString());

        assertThatThrownBy(() -> jwtUtil.validateRefreshToken(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void validateAccessToken_withTamperedToken_throwsJwtException() {
        String token    = jwtUtil.generateAccessToken(UUID.randomUUID().toString());
        String tampered = token.substring(0, token.length() - 5) + "XXXXX";

        assertThatThrownBy(() -> jwtUtil.validateAccessToken(tampered))
                .isInstanceOf(Exception.class);
    }

    @Test
    void generateAccessToken_expiredToken_throwsJwtException() throws InterruptedException {
        ReflectionTestUtils.setField(jwtUtil, "accessExpiresIn", -1L);
        String token = jwtUtil.generateAccessToken(UUID.randomUUID().toString());

        assertThatThrownBy(() -> jwtUtil.validateAccessToken(token))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void getAccessExpiresIn_returnsConfiguredValue() {
        assertThat(jwtUtil.getAccessExpiresIn()).isEqualTo(3600L);
    }
}
