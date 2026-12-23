package com.personalsite.blog.common.error;

import com.personalsite.blog.common.web.ApiMessageResolver;
import com.personalsite.blog.common.web.RequestIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.ConstraintViolationException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.validation.BindException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.ServletRequestBindingException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.util.Arrays;

/**
 * Maps every exception to the unified {code, message, requestId} body.
 * Request bodies, tokens and passwords are never logged or echoed.
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private final ApiMessageResolver messageResolver;

    public GlobalExceptionHandler(ApiMessageResolver messageResolver) {
        this.messageResolver = messageResolver;
    }

    @ExceptionHandler(ApiException.class)
    public ResponseEntity<ErrorResponse> handleApiException(ApiException ex, HttpServletRequest request,
                                                            HttpServletResponse response) {
        HttpHeaders headers = new HttpHeaders();
        if (ex instanceof RateLimitExceededException rateLimited) {
            headers.set(HttpHeaders.RETRY_AFTER, String.valueOf(rateLimited.getRetryAfterSeconds()));
        }
        return respond(request, response, ex.getStatus(), ex.getCode(), ex.getMessageKey(), headers);
    }

    @ExceptionHandler({
            MethodArgumentNotValidException.class,
            HandlerMethodValidationException.class,
            ConstraintViolationException.class,
            BindException.class,
            ServletRequestBindingException.class,
            MethodArgumentTypeMismatchException.class,
            HttpMessageNotReadableException.class
    })
    public ResponseEntity<ErrorResponse> handleValidation(Exception ex, HttpServletRequest request,
                                                          HttpServletResponse response) {
        // Do not log ex.getMessage(): Jackson parse errors may contain fragments of the request body.
        return respond(request, response, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR", "error.validation", null);
    }

    @ExceptionHandler(HttpMediaTypeNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleUnsupportedMediaType(Exception ex, HttpServletRequest request,
                                                                    HttpServletResponse response) {
        return respond(request, response, HttpStatus.UNSUPPORTED_MEDIA_TYPE, "UNSUPPORTED_MEDIA_TYPE",
                "error.unsupported_media_type", null);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ErrorResponse> handleFileTooLarge(MaxUploadSizeExceededException ex,
                                                            HttpServletRequest request,
                                                            HttpServletResponse response) {
        return respond(request, response, HttpStatus.PAYLOAD_TOO_LARGE, "FILE_TOO_LARGE",
                "error.file_too_large", null);
    }

    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ErrorResponse> handleMalformedMultipart(MultipartException ex,
                                                                  HttpServletRequest request,
                                                                  HttpServletResponse response) {
        return respond(request, response, HttpStatus.BAD_REQUEST, "VALIDATION_ERROR",
                "error.validation", null);
    }

    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ErrorResponse> handleMethodNotAllowed(Exception ex, HttpServletRequest request,
                                                               HttpServletResponse response) {
        return respond(request, response, HttpStatus.METHOD_NOT_ALLOWED, "METHOD_NOT_ALLOWED",
                "error.method_not_allowed", null);
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ErrorResponse> handleNotFound(Exception ex, HttpServletRequest request,
                                                        HttpServletResponse response) {
        return respond(request, response, HttpStatus.NOT_FOUND, "NOT_FOUND", "error.not_found", null);
    }

    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ErrorResponse> handleAccessDenied(AccessDeniedException ex, HttpServletRequest request,
                                                            HttpServletResponse response) {
        return respond(request, response, HttpStatus.FORBIDDEN, "FORBIDDEN", "error.forbidden", null);
    }

    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ErrorResponse> handleAuthentication(AuthenticationException ex, HttpServletRequest request,
                                                              HttpServletResponse response) {
        return respond(request, response, HttpStatus.UNAUTHORIZED, "UNAUTHORIZED", "error.unauthorized", null);
    }

    @ExceptionHandler(Exception.class)
    public ResponseEntity<ErrorResponse> handleUnexpected(Exception ex, HttpServletRequest request,
                                                          HttpServletResponse response) {
        String requestId = RequestIdFilter.ensure(request, response);
        String handler = Arrays.stream(ex.getStackTrace())
                .filter(frame -> frame.getClassName().startsWith("com.personalsite.blog."))
                .findFirst().map(StackTraceElement::toString).orElse("(unknown)");
        // Exception messages may contain SQL parameters, request data, and file paths.
        log.error("Unhandled exception requestId={} type={} handler={}", requestId, ex.getClass().getName(), handler);
        return respond(request, response, HttpStatus.INTERNAL_SERVER_ERROR, "INTERNAL_ERROR", "error.internal", null);
    }

    private ResponseEntity<ErrorResponse> respond(HttpServletRequest request, HttpServletResponse response,
                                                  HttpStatus status, String code, String messageKey,
                                                  HttpHeaders headers) {
        String requestId = RequestIdFilter.ensure(request, response);
        ErrorResponse body = new ErrorResponse(code, messageResolver.resolve(messageKey, request), requestId);
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON);
        if (headers != null) {
            builder.headers(headers);
        }
        return builder.body(body);
    }
}
