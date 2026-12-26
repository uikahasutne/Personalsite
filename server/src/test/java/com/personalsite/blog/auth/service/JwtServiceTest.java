package com.personalsite.blog.auth.service;

import com.personalsite.blog.auth.config.JwtProperties;
import com.personalsite.blog.auth.domain.AdminUser;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JwtServiceTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
    private static final String ISSUER = "personal-blog";

    @Test
    void issuesAndParsesHs256Token() {
        JwtService service = newService();
        AdminUser user = admin(7);
        JwtService.IssuedToken issued = service.issue(user);

        JwtService.ParsedToken parsed = service.parse(issued.token());
        assertEquals("admin-test", parsed.username(), "subject");
        assertEquals("ADMIN", parsed.role(), "role");
        assertEquals(7, parsed.tokenVersion(), "token version");
        assertEquals(issued.expiresAt(), parsed.expiresAt(), "expiresAt matches token");
        long seconds = Duration.between(Instant.now(), issued.expiresAt()).toSeconds();
        assertTrue(seconds > 14 * 60 && seconds <= 15 * 60, "15 minute lifetime");
    }

    @Test
    void rejectsExpiredWrongIssuerWrongAlgorithmAndTamperedTokens() {
        JwtService service = newService();
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();

        String expired = Jwts.builder().issuer(ISSUER).subject("admin-test")
                .claim("role", "ADMIN").claim("ver", 0)
                .issuedAt(Date.from(now.minusSeconds(1800)))
                .expiration(Date.from(now.minusSeconds(900)))
                .signWith(key, Jwts.SIG.HS256).compact();
        assertThrows(InvalidTokenException.class, () -> service.parse(expired), "expired token");

        String wrongIssuer = Jwts.builder().issuer("other").subject("admin-test")
                .claim("role", "ADMIN").claim("ver", 0)
                .issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(600)))
                .signWith(key, Jwts.SIG.HS256).compact();
        assertThrows(InvalidTokenException.class, () -> service.parse(wrongIssuer), "wrong issuer");

        String wrongAlgorithm = Jwts.builder().issuer(ISSUER).subject("admin-test")
                .claim("role", "ADMIN").claim("ver", 0)
                .issuedAt(Date.from(now)).expiration(Date.from(now.plusSeconds(600)))
                .signWith(key, Jwts.SIG.HS384).compact();
        assertThrows(InvalidTokenException.class, () -> service.parse(wrongAlgorithm), "non HS256 algorithm");

        String compressed = Jwts.builder().issuer(ISSUER).subject("admin-test")
                .claim("role", "ADMIN").claim("ver", 0).expiration(Date.from(now.plusSeconds(600)))
                .compressWith(Jwts.ZIP.DEF).signWith(key, Jwts.SIG.HS256).compact();
        assertThrows(InvalidTokenException.class, () -> service.parse(compressed));
        String valid = service.issue(admin(0)).token();
        String tampered = valid.substring(0, valid.length() - 2) + (valid.endsWith("a") ? "bb" : "aa");
        assertThrows(InvalidTokenException.class, () -> service.parse(tampered), "tampered signature");
        assertThrows(InvalidTokenException.class, () -> service.parse("not-a-token"), "malformed token");
        assertThrows(InvalidTokenException.class, () -> service.parse(""), "empty token");
    }

    private static JwtService newService() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret(SECRET);
        properties.setTtl(Duration.ofMinutes(15));
        properties.setIssuer(ISSUER);
        return new JwtService(properties);
    }

    private static AdminUser admin(int tokenVersion) {
        AdminUser user = new AdminUser();
        user.setId(1L);
        user.setUsername("admin-test");
        user.setTokenVersion(tokenVersion);
        return user;
    }
}
