package com.personalsite.blog.common.error;

/**
 * Unified error body: {code, message, requestId}.
 */
public record ErrorResponse(String code, String message, String requestId) {
}
