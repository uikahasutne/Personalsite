package com.personalsite.blog.support;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

/**
 * Test-only helper that mints tokens with arbitrary claims to exercise negative paths
 * (expired, revoked version, wrong role, wrong signature). Never used by production code.
 */
public final class TestJwtFactory {

    private TestJwtFactory() {
    }

    public static String token(String username, String role, int tokenVersion, Instant issuedAt,
                               Instant expiresAt, String issuer, String secret) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder()
                .issuer(issuer)
                .subject(username)
                .claim("role", role)
                .claim("ver", tokenVersion)
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
    }
}
