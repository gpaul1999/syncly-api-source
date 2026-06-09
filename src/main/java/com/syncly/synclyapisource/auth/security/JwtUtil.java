package com.syncly.synclyapisource.auth.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.Getter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

@Component
public class JwtUtil {

    private final SecretKey accessKey;
    private final SecretKey refreshKey;

    @Getter
    @Value("${app.jwt.expires-in}")
    private long accessExpiresIn;

    @Getter
    @Value("${app.jwt.refresh-expires-in}")
    private long refreshExpiresIn;

    public JwtUtil(
            @Value("${app.jwt.secret}") String accessSecret,
            @Value("${app.jwt.refresh-secret}") String refreshSecret) {
        this.accessKey = Keys.hmacShaKeyFor(accessSecret.getBytes(StandardCharsets.UTF_8));
        this.refreshKey = Keys.hmacShaKeyFor(refreshSecret.getBytes(StandardCharsets.UTF_8));
    }

    public String generateAccessToken(String userId) {
        return buildToken(userId, accessKey, accessExpiresIn);
    }

    public String generateRefreshToken(String userId) {
        return buildToken(userId, refreshKey, refreshExpiresIn);
    }

    public String validateAccessToken(String token) {
        return extractSubject(token, accessKey);
    }

    public String validateRefreshToken(String token) {
        return extractSubject(token, refreshKey);
    }

    private String buildToken(String subject, SecretKey key, long expiresInSeconds) {
        return Jwts.builder()
                .subject(subject)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expiresInSeconds * 1000))
                .signWith(key)
                .compact();
    }

    private String extractSubject(String token, SecretKey key) {
        Claims claims = Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
        return claims.getSubject();
    }
}
