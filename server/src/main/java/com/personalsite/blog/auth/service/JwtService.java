package com.personalsite.blog.auth.service;

import com.personalsite.blog.auth.config.JwtProperties;
import com.personalsite.blog.auth.domain.AdminUser;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;

/**
 * Issues and verifies HS256 JWT access tokens. Tokens are stateless: revocation is enforced by
 * comparing the embedded token version with admin_user.token_version on every request.
 */
@Service
public class JwtService {

    public static final String ROLE_ADMIN = "ADMIN";
    public static final String ROLE_USER = "USER";
    public static final String CLAIM_ROLE = "role";
    public static final String CLAIM_TOKEN_VERSION = "ver";

    private final SecretKey key;
    private final Duration ttl;
    private final String issuer;

    public JwtService(JwtProperties properties) {
        this.key = Keys.hmacShaKeyFor(properties.getSecret().getBytes(StandardCharsets.UTF_8));
        this.ttl = properties.getTtl();
        this.issuer = properties.getIssuer();
    }

    public IssuedToken issue(AdminUser user) {
        Instant issuedAt = Instant.now().truncatedTo(ChronoUnit.SECONDS);
        Instant expiresAt = issuedAt.plus(ttl);
        String token = Jwts.builder()
                .issuer(issuer)
                .subject(user.getUsername())
                .claim(CLAIM_ROLE, ROLE_ADMIN)
                .claim(CLAIM_TOKEN_VERSION, user.getTokenVersion())
                .issuedAt(Date.from(issuedAt))
                .expiration(Date.from(expiresAt))
                .signWith(key, Jwts.SIG.HS256)
                .compact();
        return new IssuedToken(token, expiresAt);
    }

    public ParsedToken parse(String token) {
        if (token == null || token.length() > 4096 || token.chars().filter(ch -> ch == '.').count() != 2) {
            throw new InvalidTokenException();
        }
        try {
            Jws<Claims> jws = Jwts.parser()
                    // This application only issues uncompressed, signed access tokens.
                    .zip().clear().and()
                    .verifyWith(key)
                    .requireIssuer(issuer)
                    .clockSkewSeconds(0)
                    .build()
                    .parseSignedClaims(token);
            if (!Jwts.SIG.HS256.getId().equals(jws.getHeader().getAlgorithm())) {
                throw new InvalidTokenException();
            }
            Claims claims = jws.getPayload();
            String username = claims.getSubject();
            Object roleClaim = claims.get(CLAIM_ROLE);
            Object versionClaim = claims.get(CLAIM_TOKEN_VERSION);
            Date expiration = claims.getExpiration();
            if (username == null || username.isBlank()
                    || !(roleClaim instanceof String role) || !isKnownRole(role)
                    || !(versionClaim instanceof Number versionNumber)
                    || expiration == null) {
                throw new InvalidTokenException();
            }
            long version = versionNumber.longValue();
            if (version < 0 || version > Integer.MAX_VALUE) {
                throw new InvalidTokenException();
            }
            return new ParsedToken(username, role, (int) version, expiration.toInstant());
        } catch (JwtException | IllegalArgumentException ex) {
            throw new InvalidTokenException();
        }
    }

    public static boolean isKnownRole(String role) {
        return ROLE_ADMIN.equals(role) || ROLE_USER.equals(role);
    }

    public record IssuedToken(String token, Instant expiresAt) {
    }

    public record ParsedToken(String username, String role, int tokenVersion, Instant expiresAt) {
    }
}
