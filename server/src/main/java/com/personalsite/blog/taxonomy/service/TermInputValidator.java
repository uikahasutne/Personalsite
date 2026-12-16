package com.personalsite.blog.taxonomy.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.common.web.RequestParams;

/**
 * Validates the {@code {name}} body used by admin category/tag create and rename. CORE term
 * name rule: trimmed, 1-40 Unicode code points. Unknown or missing fields and non-string names
 * are rejected with 400 VALIDATION_ERROR before any database access.
 */
public final class TermInputValidator {

    public static final int MAX_NAME_CHARS = 40;
    private static final int MAX_QUERY_CHARS = 100;

    private TermInputValidator() {
    }

    public static String validateName(JsonNode body) {
        if (body == null || !body.isObject() || body.size() != 1) {
            throw ApiException.validation();
        }
        JsonNode nameNode = body.get("name");
        if (nameNode == null || !nameNode.isTextual() || nameNode.isNull()) {
            throw ApiException.validation();
        }
        String name = nameNode.textValue().strip();
        if (name.isEmpty() || RequestParams.charCount(name) > MAX_NAME_CHARS) {
            throw ApiException.validation();
        }
        return name;
    }

    /**
     * Builds an escaped LIKE pattern for the admin list filter ({@code q} trimmed, at most 100
     * characters). Reserved LIKE characters are escaped with '!' so they match literally.
     */
    public static String buildQueryLike(String raw) {
        if (raw == null) {
            return null;
        }
        String q = raw.strip();
        if (q.isEmpty()) {
            return null;
        }
        if (RequestParams.charCount(q) > MAX_QUERY_CHARS) {
            throw ApiException.validation();
        }
        StringBuilder escaped = new StringBuilder(q.length());
        for (int i = 0; i < q.length(); i++) {
            char c = q.charAt(i);
            if (c == '!' || c == '%' || c == '_') {
                escaped.append('!');
            }
            escaped.append(c);
        }
        return escaped.toString();
    }
}
