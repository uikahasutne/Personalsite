package com.personalsite.blog.common.openapi;

import com.personalsite.blog.common.error.RestErrorWriter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;

/**
 * Documentation endpoints are local-development only. When app.openapi.enabled is false, any
 * request to springdoc/Knife4j paths is answered with the unified 404 body (even if a Knife4j UI
 * static resource happens to be on the classpath).
 */
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 5)
public class OpenApiDocsGuardFilter extends OncePerRequestFilter {

    private static final Set<String> EXACT_PATHS = Set.of(
            "/v3/api-docs", "/swagger-ui.html", "/doc.html", "/favicon.ico");

    private final boolean openapiEnabled;
    private final RestErrorWriter errorWriter;

    public OpenApiDocsGuardFilter(@Value("${app.openapi.enabled:false}") boolean openapiEnabled,
                                  RestErrorWriter errorWriter) {
        this.openapiEnabled = openapiEnabled;
        this.errorWriter = errorWriter;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return openapiEnabled || !isDocsPath(request.getRequestURI());
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        errorWriter.write(request, response, HttpStatus.NOT_FOUND, "NOT_FOUND", "error.not_found", null);
    }

    private static boolean isDocsPath(String uri) {
        return EXACT_PATHS.contains(uri)
                || uri.startsWith("/v3/api-docs/")
                || uri.startsWith("/swagger-ui/")
                || uri.startsWith("/webjars/");
    }
}
