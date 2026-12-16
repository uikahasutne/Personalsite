package com.personalsite.blog.auth.config;

import jakarta.annotation.PostConstruct;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@ConfigurationProperties(prefix = "app.auth.rate-limit")
public class RateLimitProperties {

    private int maxAttempts = 10;
    private Duration window = Duration.ofMinutes(1);

    @PostConstruct
    void validate() {
        if (maxAttempts < 1) {
            throw new IllegalStateException("app.auth.rate-limit.max-attempts must be at least 1");
        }
        if (window == null || window.isZero() || window.isNegative()) {
            throw new IllegalStateException("app.auth.rate-limit.window must be a positive duration");
        }
    }

    public int getMaxAttempts() {
        return maxAttempts;
    }

    public void setMaxAttempts(int maxAttempts) {
        this.maxAttempts = maxAttempts;
    }

    public Duration getWindow() {
        return window;
    }

    public void setWindow(Duration window) {
        this.window = window;
    }
}
