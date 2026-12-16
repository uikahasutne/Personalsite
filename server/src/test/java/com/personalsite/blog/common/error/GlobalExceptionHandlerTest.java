package com.personalsite.blog.common.error;

import com.personalsite.blog.common.web.ApiMessageResolver;
import com.personalsite.blog.common.web.RequestIdFilter;
import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSource;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(new ApiMessageResolver(messageSource()));

    @Test
    void unexpectedExceptionReturnsUnified500WithoutLeakingDetails() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/health");
        request.setAttribute(RequestIdFilter.ATTRIBUTE, "req-fixed-1");
        MockHttpServletResponse response = new MockHttpServletResponse();

        ResponseEntity<ErrorResponse> entity = handler.handleUnexpected(
                new RuntimeException("sensitive-internal-detail"), request, response);

        assertEquals(500, entity.getStatusCode().value(), "status");
        ErrorResponse body = entity.getBody();
        assertNotNull(body, "body");
        assertEquals("INTERNAL_ERROR", body.code(), "code");
        assertEquals("req-fixed-1", body.requestId(), "requestId");
        assertFalse(body.message().contains("sensitive-internal-detail"), "message must not leak details");
        assertEquals("req-fixed-1", response.getHeader("X-Request-Id"), "header matches requestId");
    }

    @Test
    void healthFailureMapsTo503ServiceUnavailable() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/health");
        request.setAttribute(RequestIdFilter.ATTRIBUTE, "req-fixed-2");
        MockHttpServletResponse response = new MockHttpServletResponse();

        ResponseEntity<ErrorResponse> entity = handler.handleApiException(ApiException.serviceUnavailable(), request, response);

        assertEquals(503, entity.getStatusCode().value(), "status");
        ErrorResponse body = entity.getBody();
        assertNotNull(body, "body");
        assertEquals("SERVICE_UNAVAILABLE", body.code(), "code");
        assertEquals("req-fixed-2", body.requestId(), "requestId");
    }

    private static MessageSource messageSource() {
        StaticMessageSource source = new StaticMessageSource();
        source.addMessage("error.internal", Locale.SIMPLIFIED_CHINESE, "服务器内部错误");
        source.addMessage("error.service_unavailable", Locale.SIMPLIFIED_CHINESE, "服务暂时不可用");
        return source;
    }
}
