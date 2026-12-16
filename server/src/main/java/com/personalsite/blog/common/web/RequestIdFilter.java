package com.personalsite.blog.common.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;

/**
 * Generates the server-side request id, exposes it as X-Request-Id and logs one access line
 * per request. Request bodies, Authorization headers, tokens and passwords are never logged.
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class RequestIdFilter extends OncePerRequestFilter {

    public static final String HEADER = "X-Request-Id";
    public static final String ATTRIBUTE = RequestIdFilter.class.getName() + ".requestId";
    private static final String MDC_KEY = "requestId";
    private static final Logger log = LoggerFactory.getLogger(RequestIdFilter.class);

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String requestId = UUID.randomUUID().toString();
        request.setAttribute(ATTRIBUTE, requestId);
        response.setHeader(HEADER, requestId);
        MDC.put(MDC_KEY, requestId);
        int status = 500;
        long startedAt = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
            status = response.getStatus();
        } finally {
            long durationMs = (System.nanoTime() - startedAt) / 1_000_000L;
            log.info("http_request requestId={} method={} path={} status={} durationMs={} client={}",
                    requestId, request.getMethod(), request.getRequestURI(), status, durationMs, request.getRemoteAddr());
            MDC.remove(MDC_KEY);
        }
    }

    /**
     * Returns the request id stored on the request, creating and attaching one if an error
     * happens outside the normal filter flow.
     */
    public static String ensure(HttpServletRequest request, HttpServletResponse response) {
        Object existing = request.getAttribute(ATTRIBUTE);
        String requestId = existing instanceof String value && !value.isBlank()
                ? value
                : UUID.randomUUID().toString();
        request.setAttribute(ATTRIBUTE, requestId);
        if (response != null && response.getHeader(HEADER) == null) {
            response.setHeader(HEADER, requestId);
        }
        return requestId;
    }
}
