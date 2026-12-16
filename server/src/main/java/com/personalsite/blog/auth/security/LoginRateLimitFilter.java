package com.personalsite.blog.auth.security;

import com.personalsite.blog.auth.service.LoginRateLimiter;
import com.personalsite.blog.common.error.RestErrorWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Applies the per-source login rate limit before the request reaches Spring MVC, so malformed
 * login attempts are counted as well. The source is the socket peer address; X-Forwarded-For
 * and Forwarded are deliberately ignored.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 10)
public class LoginRateLimitFilter extends OncePerRequestFilter {

    private static final String LOGIN_PATH = "/api/v1/admin/auth/login";

    private final LoginRateLimiter rateLimiter;
    private final RestErrorWriter errorWriter;

    public LoginRateLimitFilter(LoginRateLimiter rateLimiter, RestErrorWriter errorWriter) {
        this.rateLimiter = rateLimiter;
        this.errorWriter = errorWriter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !("POST".equalsIgnoreCase(request.getMethod()) && LOGIN_PATH.equals(request.getRequestURI()));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        LoginRateLimiter.Decision decision = rateLimiter.tryAcquire(request.getRemoteAddr());
        if (!decision.allowed()) {
            HttpHeaders headers = new HttpHeaders();
            headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(decision.retryAfterSeconds()));
            errorWriter.write(request, response, HttpStatus.TOO_MANY_REQUESTS, "RATE_LIMITED",
                    "error.rate_limited", headers);
            return;
        }
        filterChain.doFilter(request, response);
    }
}
