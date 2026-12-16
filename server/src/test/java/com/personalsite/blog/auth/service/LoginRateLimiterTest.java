package com.personalsite.blog.auth.service;

import com.personalsite.blog.auth.config.RateLimitProperties;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LoginRateLimiterTest {

    @Test
    void limitsPerSourceAndResetsAfterWindow() {
        MutableClock clock = new MutableClock(Instant.parse("2026-01-01T00:00:00Z"));
        RateLimitProperties properties = new RateLimitProperties();
        properties.setMaxAttempts(2);
        properties.setWindow(Duration.ofSeconds(10));
        LoginRateLimiter limiter = new LoginRateLimiter(properties, clock);

        assertTrue(limiter.tryAcquire("127.0.0.1").allowed(), "first attempt allowed");
        assertTrue(limiter.tryAcquire("127.0.0.1").allowed(), "second attempt allowed");

        LoginRateLimiter.Decision denied = limiter.tryAcquire("127.0.0.1");
        assertFalse(denied.allowed(), "third attempt denied");
        assertEquals(10L, denied.retryAfterSeconds(), "retry after full window");

        assertTrue(limiter.tryAcquire("127.0.0.2").allowed(), "other sources have separate buckets");

        clock.advance(Duration.ofSeconds(4));
        LoginRateLimiter.Decision stillDenied = limiter.tryAcquire("127.0.0.1");
        assertFalse(stillDenied.allowed(), "still denied inside window");
        assertEquals(6L, stillDenied.retryAfterSeconds(), "retry after shrinks inside window");

        clock.advance(Duration.ofSeconds(6));
        assertTrue(limiter.tryAcquire("127.0.0.1").allowed(), "allowed again after window");
        assertTrue(limiter.tryAcquire("127.0.0.1").allowed(), "second attempt in new window allowed");
        assertFalse(limiter.tryAcquire("127.0.0.1").allowed(), "third attempt in new window denied");
        assertTrue(limiter.tryAcquire("127.0.0.2").allowed(), "other source window also reset");
        assertTrue(limiter.tryAcquire("127.0.0.2").allowed(), "second attempt for other source allowed");
        assertFalse(limiter.tryAcquire("127.0.0.2").allowed(), "third attempt for other source denied");
    }

    private static final class MutableClock extends Clock {

        private Instant now;

        private MutableClock(Instant now) {
            this.now = now;
        }

        void advance(Duration duration) {
            now = now.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
