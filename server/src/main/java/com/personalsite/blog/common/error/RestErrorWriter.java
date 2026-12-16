package com.personalsite.blog.common.error;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalsite.blog.common.web.ApiMessageResolver;
import com.personalsite.blog.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

/**
 * Writes the unified error JSON from servlet filters and Spring Security handlers, which run
 * outside the Spring MVC exception handler.
 */
@Component
public class RestErrorWriter {

    private final ObjectMapper objectMapper;
    private final ApiMessageResolver messageResolver;

    public RestErrorWriter(ObjectMapper objectMapper, ApiMessageResolver messageResolver) {
        this.objectMapper = objectMapper;
        this.messageResolver = messageResolver;
    }

    public void write(HttpServletRequest request, HttpServletResponse response, HttpStatus status,
                      String code, String messageKey, HttpHeaders extraHeaders) throws IOException {
        String requestId = RequestIdFilter.ensure(request, response);
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        if (extraHeaders != null) {
            extraHeaders.forEach((name, values) -> values.forEach(value -> response.setHeader(name, value)));
        }
        ErrorResponse body = new ErrorResponse(code, messageResolver.resolve(messageKey, request), requestId);
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
