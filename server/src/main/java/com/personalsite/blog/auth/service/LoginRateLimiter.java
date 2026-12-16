package com.personalsite.blog.auth.service;

import com.personalsite.blog.auth.config.RateLimitProperties;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

/**
 * In-memory fixed-window login rate limiter keyed by client source address. The key is derived
 * from the socket peer address only; forwarded headers are never consulted.
 */
@Component
public class LoginRateLimiter {

    private static final int PRUNE_THRESHOLD = 1024;

    private final int maxAttempts;
    private final Duration window;
    private final Clock clock;
    private final ConcurrentHashMap<String, WindowState> windows = new ConcurrentHashMap<>();

    @Autowired
    public LoginRateLimiter(RateLimitProperties properties) {
        this(properties, Clock.systemUTC());
    }

    LoginRateLimiter(RateLimitProperties properties, Clock clock) {
        this.maxAttempts = properties.getMaxAttempts();
        this.window = properties.getWindow();
        this.clock = clock;
    }

    public Decision tryAcquire(String source) {
        String key = source == null || source.isBlank() ? "unknown" : source;
        Instant now = clock.instant();
        pruneIfNeeded(now);
        WindowState state = windows.computeIfAbsent(key, ignored -> new WindowState(now));
        synchronized (state) {
            long elapsedMillis = Duration.between(state.windowStart, now).toMillis();
            if (elapsedMillis >= window.toMillis()) {
                state.windowStart = now;
                state.count = 0;
            }
            if (state.count >= maxAttempts) {
                long remaining = window.toMillis() - Math.max(0L, Duration.between(state.windowStart, now).toMillis());
                long retryAfterSeconds = Math.max(1L, (remaining + 999L) / 1000L);
                return Decision.reject(retryAfterSeconds);
            }
            state.count++;
            return Decision.permit();
        }
    }

    private void pruneIfNeeded(Instant now) {
        if (windows.size() < PRUNE_THRESHOLD) {
            return;
        }
        windows.entrySet().removeIf(entry -> {
            WindowState state = entry.getValue();
            synchronized (state) {
                return Duration.between(state.windowStart, now).toMillis() >= window.toMillis();
            }
        });
    }

    private static final class WindowState {
        private Instant windowStart;
        private int count;

        private WindowState(Instant windowStart) {
            this.windowStart = windowStart;
        }
    }

    public record Decision(boolean allowed, long retryAfterSeconds) {

        static Decision permit() {
            return new Decision(true, 0L);
        }

        static Decision reject(long retryAfterSeconds) {
            return new Decision(false, retryAfterSeconds);
        }
    }
}
