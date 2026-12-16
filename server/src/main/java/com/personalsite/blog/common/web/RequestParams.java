package com.personalsite.blog.common.web;

import com.personalsite.blog.common.error.ApiException;

/**
 * Parses and validates query/path parameters shared by the article endpoints.
 * Invalid values always map to 400 VALIDATION_ERROR instead of leaking conversion details.
 */
public final class RequestParams {

    public static final int DEFAULT_PAGE = 1;
    public static final int DEFAULT_SIZE = 20;
    public static final int MAX_SIZE = 100;

    private RequestParams() {
    }

    public static int page(String raw) {
        if (raw == null || raw.isEmpty()) {
            return DEFAULT_PAGE;
        }
        long value = parseDigits(raw);
        if (value < 1 || value > Integer.MAX_VALUE) {
            throw ApiException.validation();
        }
        return (int) value;
    }

    public static int size(String raw) {
        if (raw == null || raw.isEmpty()) {
            return DEFAULT_SIZE;
        }
        long value = parseDigits(raw);
        if (value < 1 || value > MAX_SIZE) {
            throw ApiException.validation();
        }
        return (int) value;
    }

    public static Long optionalId(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return parseDigits(raw);
    }

    public static Long requiredId(String raw) {
        if (raw == null || raw.isBlank()) {
            throw ApiException.validation();
        }
        return parseDigits(raw);
    }

    public static int charCount(String value) {
        return value.codePointCount(0, value.length());
    }

    private static long parseDigits(String raw) {
        if (raw.isEmpty()) {
            throw ApiException.validation();
        }
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c < '0' || c > '9') {
                throw ApiException.validation();
            }
        }
        try {
            return Long.parseLong(raw);
        } catch (NumberFormatException ex) {
            throw ApiException.validation();
        }
    }
}
