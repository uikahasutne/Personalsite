package com.personalsite.blog.common.error;

import org.springframework.http.HttpStatus;

/**
 * Login rate limit exceeded. The retry-after value is exposed through the Retry-After header.
 */
public class RateLimitExceededException extends ApiException {

    private final long retryAfterSeconds;

    public RateLimitExceededException(long retryAfterSeconds) {
        super(HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED", "error.rate_limited");
        this.retryAfterSeconds = Math.max(1L, retryAfterSeconds);
    }

    public long getRetryAfterSeconds() {
        return retryAfterSeconds;
    }
}
