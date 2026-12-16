package com.personalsite.blog.common.web;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.media.service.MediaUrls;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Strict JSON field readers shared by the feature-module validators (T08B / FEATURES).
 * Every violation maps to the unified 400 VALIDATION_ERROR; unknown or missing fields are
 * rejected so a write only ever accepts business fields plus sortOrder and published.
 */
public final class JsonFields {

    public static final int MAX_URL_CHARS = 500;
    public static final int MAX_IMAGE_URL_CHARS = 255;

    private static final Pattern DECIMAL_ONE = Pattern.compile("^-?\\d+(\\.\\d)?$");
    private static final Pattern DIGITS = Pattern.compile("^[0-9]{1,32}$");

    private JsonFields() {
    }

    public static void requireObject(JsonNode node) {
        if (node == null || !node.isObject()) {
            throw ApiException.validation();
        }
    }

    /**
     * Requires the node to be an object with exactly the given field names (no more, no fewer).
     */
    public static void requireExactFields(JsonNode node, Set<String> expected) {
        requireObject(node);
        Set<String> actual = new LinkedHashSet<>();
        Iterator<String> names = node.fieldNames();
        while (names.hasNext()) {
            actual.add(names.next());
        }
        if (actual.size() != node.size() || !actual.equals(expected)) {
            throw ApiException.validation();
        }
    }

    public static String requireText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isTextual()) {
            throw ApiException.validation();
        }
        return value.textValue();
    }

    public static String requireMaxText(JsonNode node, String field, int maxChars) {
        String value = requireText(node, field);
        if (RequestParams.charCount(value) > maxChars) {
            throw ApiException.validation();
        }
        return value;
    }

    /**
     * Required text trimmed of surrounding whitespace, 1..maxChars code points.
     */
    public static String requireTrimmed(JsonNode node, String field, int maxChars) {
        String value = requireText(node, field).strip();
        int count = RequestParams.charCount(value);
        if (count < 1 || count > maxChars) {
            throw ApiException.validation();
        }
        return value;
    }

    /**
     * Optional plain text: trimmed, possibly empty, at most maxChars code points.
     */
    public static String optionalTrimmed(JsonNode node, String field, int maxChars) {
        String value = requireText(node, field).strip();
        if (RequestParams.charCount(value) > maxChars) {
            throw ApiException.validation();
        }
        return value;
    }

    public static boolean requireBoolean(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isBoolean()) {
            throw ApiException.validation();
        }
        return value.booleanValue();
    }

    public static int requireNonNegativeInt(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isIntegralNumber() || !value.canConvertToInt()) {
            throw ApiException.validation();
        }
        int result = value.intValue();
        if (result < 0) {
            throw ApiException.validation();
        }
        return result;
    }

    /**
     * Nullable decimal with at most one fractional digit. Accepts a JSON number or a plain
     * decimal string (for example "8.5"); exponent notation and non-numeric text are rejected.
     */
    public static String optionalOneDecimal(JsonNode node, String field, double min, double max) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String raw;
        if (value.isNumber()) {
            raw = value.decimalValue().stripTrailingZeros().toPlainString();
        } else if (value.isTextual()) {
            raw = value.textValue().strip();
        } else {
            throw ApiException.validation();
        }
        if (raw.isEmpty() || raw.length() > 20 || !DECIMAL_ONE.matcher(raw).matches()) {
            throw ApiException.validation();
        }
        double parsed = Double.parseDouble(raw);
        if (parsed < min || parsed > max) {
            throw ApiException.validation();
        }
        return raw;
    }

    /**
     * Required decimal with at most one fractional digit (non-negative).
     */
    public static String requireOneDecimal(JsonNode node, String field, double min, double max) {
        String result = optionalOneDecimal(node, field, min, max);
        if (result == null) {
            throw ApiException.validation();
        }
        return result;
    }

    public static String nullableSteamAppId(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isTextual()) {
            throw ApiException.validation();
        }
        String raw = value.textValue().strip();
        if (raw.isEmpty()) {
            return null;
        }
        if (!DIGITS.matcher(raw).matches()) {
            throw ApiException.validation();
        }
        return raw;
    }

    /**
     * Empty string or an exact local media URL {@code /api/v1/media/{32 lowercase hex}}.
     * Returns the storage key (or null when empty) and records it for the media reference guard.
     */
    public static String optionalMedia(JsonNode node, String field, Set<String> mediaKeys) {
        String value = requireText(node, field);
        if (value.isEmpty()) {
            return "";
        }
        String key = MediaUrls.keyFromExactUrl(value);
        if (key == null) {
            throw ApiException.validation();
        }
        mediaKeys.add(key);
        return value;
    }

    /**
     * Required exact local media URL; returns {url, storageKey} through the media key set.
     */
    public static String requiredMedia(JsonNode node, String field, Set<String> mediaKeys) {
        String value = requireText(node, field);
        String key = MediaUrls.keyFromExactUrl(value);
        if (key == null) {
            throw ApiException.validation();
        }
        mediaKeys.add(key);
        return value;
    }

    /**
     * Array of local media URLs (possibly empty), at most maxItems entries.
     */
    public static List<String> mediaArray(JsonNode node, String field, int maxItems, Set<String> mediaKeys) {
        JsonNode array = node.get(field);
        if (array == null || !array.isArray() || array.size() > maxItems) {
            throw ApiException.validation();
        }
        List<String> result = new ArrayList<>();
        for (JsonNode item : array) {
            if (!item.isTextual()) {
                throw ApiException.validation();
            }
            String value = item.textValue();
            String key = MediaUrls.keyFromExactUrl(value);
            if (key == null) {
                throw ApiException.validation();
            }
            mediaKeys.add(key);
            result.add(value);
        }
        return List.copyOf(result);
    }

    /**
     * Empty string or an absolute HTTPS URL without embedded credentials, at most 500 chars.
     */
    public static String optionalHttpsUrl(JsonNode node, String field) {
        String value = requireText(node, field).strip();
        if (value.isEmpty()) {
            return "";
        }
        if (!isValidHttpsUrl(value)) {
            throw ApiException.validation();
        }
        return value;
    }

    public static boolean isValidHttpsUrl(String url) {
        if (url == null || url.isEmpty() || RequestParams.charCount(url) > MAX_URL_CHARS) {
            return false;
        }
        for (int i = 0; i < url.length(); ) {
            int cp = url.codePointAt(i);
            if (Character.isWhitespace(cp) || Character.isISOControl(cp)) {
                return false;
            }
            i += Character.charCount(cp);
        }
        URI uri;
        try {
            uri = new URI(url);
        } catch (URISyntaxException ex) {
            return false;
        }
        if (!uri.isAbsolute() || uri.getScheme() == null || !"https".equalsIgnoreCase(uri.getScheme())) {
            return false;
        }
        if (uri.getRawUserInfo() != null || uri.getUserInfo() != null) {
            return false;
        }
        String rawAuthority = uri.getRawAuthority();
        if (rawAuthority != null && rawAuthority.contains("@")) {
            return false;
        }
        String host = uri.getHost();
        return host != null && !host.isBlank();
    }

    /**
     * Optional string array of short deduplicated texts: each trimmed item 1..maxItemChars code
     * points, at most maxItems entries after removing duplicates while preserving first-seen order.
     */
    public static List<String> shortTextList(JsonNode node, String field, int maxItems, int maxItemChars) {
        JsonNode array = node.get(field);
        if (array == null || !array.isArray()) {
            throw ApiException.validation();
        }
        Set<String> seen = new LinkedHashSet<>();
        for (JsonNode item : array) {
            if (!item.isTextual()) {
                throw ApiException.validation();
            }
            String value = item.textValue().strip();
            int count = RequestParams.charCount(value);
            if (count < 1 || count > maxItemChars) {
                throw ApiException.validation();
            }
            seen.add(value);
        }
        if (seen.size() > maxItems) {
            throw ApiException.validation();
        }
        return List.copyOf(seen);
    }

    /**
     * Adds sortOrder (non-negative integer, default 0) and published (boolean, default false)
     * from the write body. Fields must be present when sent, but both are optional.
     */
    public static SortPublish sortAndPublish(JsonNode node, int defaultSortOrder, boolean defaultPublished) {
        int sortOrder = defaultSortOrder;
        JsonNode sortNode = node.get("sortOrder");
        if (sortNode != null) {
            if (!sortNode.isIntegralNumber() || !sortNode.canConvertToInt() || sortNode.intValue() < 0) {
                throw ApiException.validation();
            }
            sortOrder = sortNode.intValue();
        }
        boolean published = defaultPublished;
        JsonNode publishedNode = node.get("published");
        if (publishedNode != null) {
            if (!publishedNode.isBoolean()) {
                throw ApiException.validation();
            }
            published = publishedNode.booleanValue();
        }
        return new SortPublish(sortOrder, published);
    }

    public record SortPublish(int sortOrder, boolean published) {
    }

    /**
     * Builds a mutable copy of the first {@code knownFields} field names into a LinkedHashSet.
     */
    public static Set<String> fields(String... names) {
        Set<String> set = new LinkedHashSet<>();
        for (String name : names) {
            set.add(name);
        }
        return set;
    }

    /**
     * Parses the standard list query parameters (page, size and an optional fixed extra param
     * such as albumId) using the shared strict single-value rules.
     */
    public static Map<String, String> listQuery(jakarta.servlet.http.HttpServletRequest request, Set<String> allowed) {
        QueryParams.rejectUnknown(request, allowed);
        Map<String, String> values = new LinkedHashMap<>();
        for (String name : allowed) {
            values.put(name, request.getParameter(name));
        }
        return values;
    }
}
