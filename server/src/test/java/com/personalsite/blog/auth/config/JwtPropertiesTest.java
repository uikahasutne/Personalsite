package com.personalsite.blog.auth.config;

import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class JwtPropertiesTest {

    @Test
    void rejectsMissingOrShortSecret() {
        JwtProperties missing = new JwtProperties();
        assertThrows(IllegalStateException.class, missing::validate, "missing secret must fail");

        JwtProperties shortSecret = new JwtProperties();
        shortSecret.setSecret("0123456789abcdef0123456789abcde");
        assertThrows(IllegalStateException.class, shortSecret::validate, "31 byte secret must fail");
    }

    @Test
    void accepts32ByteSecretAndPositiveTtl() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("0123456789abcdef0123456789abcdef");
        properties.setTtl(Duration.ofMinutes(15));
        assertDoesNotThrow(properties::validate, "32 byte secret is accepted");
    }

    @Test
    void rejectsNonPositiveTtl() {
        JwtProperties properties = new JwtProperties();
        properties.setSecret("0123456789abcdef0123456789abcdef");
        properties.setTtl(Duration.ZERO);
        assertThrows(IllegalStateException.class, properties::validate, "zero ttl must fail");
    }
}
