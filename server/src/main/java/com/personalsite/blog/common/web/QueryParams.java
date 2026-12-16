package com.personalsite.blog.common.web;

import com.personalsite.blog.common.error.ApiException;
import jakarta.servlet.http.HttpServletRequest;

import java.util.Map;
import java.util.Set;

/**
 * Validates query string parameters for endpoints that accept only a fixed set of single-valued
 * parameters. Unknown, repeated or empty parameter entries map to 400 VALIDATION_ERROR.
 */
public final class QueryParams {

    private QueryParams() {
    }

    public static void rejectUnknown(HttpServletRequest request, Set<String> allowed) {
        for (Map.Entry<String, String[]> entry : request.getParameterMap().entrySet()) {
            String name = entry.getKey();
            String[] values = entry.getValue();
            if (!allowed.contains(name) || values == null || values.length != 1) {
                throw ApiException.validation();
            }
        }
    }
}
