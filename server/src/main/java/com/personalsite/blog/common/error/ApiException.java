package com.personalsite.blog.common.error;

import org.springframework.http.HttpStatus;

/**
 * Controlled API error. Carries only a message key; the human readable text is resolved
 * through the i18n message source so that internal details never leak to clients.
 */
public class ApiException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final String messageKey;

    public ApiException(HttpStatus status, String code, String messageKey) {
        super(code);
        this.status = status;
        this.code = code;
        this.messageKey = messageKey;
    }

    public HttpStatus getStatus() {
        return status;
    }

    public String getCode() {
        return code;
    }

    public String getMessageKey() {
        return messageKey;
    }

    public static ApiException validation() {
        return new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "error.validation");
    }

    public static ApiException invalidCredentials() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "error.invalid_credentials");
    }

    public static ApiException unauthorized() {
        return new ApiException(HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "error.unauthorized");
    }

    public static ApiException forbidden() {
        return new ApiException(HttpStatus.FORBIDDEN, "FORBIDDEN", "error.forbidden");
    }

    public static ApiException notFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "NOT_FOUND", "error.not_found");
    }

    public static ApiException articleNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "ARTICLE_NOT_FOUND", "error.article_not_found");
    }

    public static ApiException slugConflict() {
        return new ApiException(HttpStatus.CONFLICT, "SLUG_CONFLICT", "error.slug_conflict");
    }

    public static ApiException articlePublished() {
        return new ApiException(HttpStatus.CONFLICT, "ARTICLE_PUBLISHED", "error.article_published");
    }

    public static ApiException termNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "TERM_NOT_FOUND", "error.term_not_found");
    }

    public static ApiException termConflict() {
        return new ApiException(HttpStatus.CONFLICT, "TERM_CONFLICT", "error.term_conflict");
    }

    public static ApiException termInUse() {
        return new ApiException(HttpStatus.CONFLICT, "TERM_IN_USE", "error.term_in_use");
    }

    public static ApiException resourceNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "RESOURCE_NOT_FOUND", "error.resource_not_found");
    }

    public static ApiException resourceInUse() {
        return new ApiException(HttpStatus.CONFLICT, "RESOURCE_IN_USE", "error.resource_in_use");
    }

    public static ApiException mediaNotFound() {
        return new ApiException(HttpStatus.NOT_FOUND, "MEDIA_NOT_FOUND", "error.media_not_found");
    }

    public static ApiException mediaInUse() {
        return new ApiException(HttpStatus.CONFLICT, "MEDIA_IN_USE", "error.media_in_use");
    }

    public static ApiException settingsConflict() {
        return new ApiException(HttpStatus.CONFLICT, "SETTINGS_CONFLICT", "error.settings_conflict");
    }

    public static ApiException invalidImage() {
        return new ApiException(HttpStatus.BAD_REQUEST, "INVALID_IMAGE", "error.invalid_image");
    }

    public static ApiException fileTooLarge() {
        return new ApiException(HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE", "error.file_too_large");
    }

    public static ApiException methodNotAllowed() {
        return new ApiException(HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED", "error.method_not_allowed");
    }

    public static ApiException unsupportedMediaType() {
        return new ApiException(HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE", "error.unsupported_media_type");
    }

    public static ApiException serviceUnavailable() {
        return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "SERVICE_UNAVAILABLE", "error.service_unavailable");
    }

    public static ApiException internalError() {
        return new ApiException(HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "error.internal");
    }
}
