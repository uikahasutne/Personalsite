package com.personalsite.blog.common.error;

import com.personalsite.blog.common.web.ApiMessageResolver;
import com.personalsite.blog.common.web.RequestIdFilter;
import jakarta.servlet.RequestDispatcher;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.boot.web.servlet.error.ErrorController;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Objects;

/**
 * Replaces the default Whitelabel error page so that container-level errors also use the
 * unified error format and carry a request id.
 */
@RestController
public class ApiErrorController implements ErrorController {

    private final ApiMessageResolver messageResolver;

    public ApiErrorController(ApiMessageResolver messageResolver) {
        this.messageResolver = messageResolver;
    }

    @RequestMapping("/error")
    public ResponseEntity<ErrorResponse> handleError(HttpServletRequest request, HttpServletResponse response) {
        Object statusAttribute = request.getAttribute(RequestDispatcher.ERROR_STATUS_CODE);
        int statusCode = statusAttribute instanceof Integer value ? value : 500;
        HttpStatus status = Objects.requireNonNullElse(HttpStatus.resolve(statusCode), HttpStatus.INTERNAL_SERVER_ERROR);
        String[] mapping = map(status);
        String requestId = RequestIdFilter.ensure(request, response);
        response.setHeader(RequestIdFilter.HEADER, requestId);
        ErrorResponse body = new ErrorResponse(mapping[0], messageResolver.resolve(mapping[1], request), requestId);
        return ResponseEntity.status(status).contentType(MediaType.APPLICATION_JSON).body(body);
    }

    private static String[] map(HttpStatus status) {
        return switch (status) {
            case BAD_REQUEST -> new String[]{"VALIDATION_ERROR", "error.validation"};
            case UNAUTHORIZED -> new String[]{"UNAUTHORIZED", "error.unauthorized"};
            case FORBIDDEN -> new String[]{"FORBIDDEN", "error.forbidden"};
            case NOT_FOUND -> new String[]{"NOT_FOUND", "error.not_found"};
            case METHOD_NOT_ALLOWED -> new String[]{"METHOD_NOT_ALLOWED", "error.method_not_allowed"};
            case UNSUPPORTED_MEDIA_TYPE -> new String[]{"UNSUPPORTED_MEDIA_TYPE", "error.unsupported_media_type"};
            case TOO_MANY_REQUESTS -> new String[]{"RATE_LIMITED", "error.rate_limited"};
            case PAYLOAD_TOO_LARGE -> new String[]{"FILE_TOO_LARGE", "error.file_too_large"};
            case SERVICE_UNAVAILABLE -> new String[]{"SERVICE_UNAVAILABLE", "error.service_unavailable"};
            default -> status.is4xxClientError()
                    ? new String[]{"VALIDATION_ERROR", "error.validation"}
                    : new String[]{"INTERNAL_ERROR", "error.internal"};
        };
    }
}
