package com.personalsite.blog.media.service;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Parses and extracts the fixed local media URLs ({@code /api/v1/media/{key}}).
 * Only the exact, lowercase 32-hex local URL format is recognized; external URLs and malformed
 * keys are never treated as local media references.
 */
public final class MediaUrls {

    private static final Pattern EXACT_URL = Pattern.compile(
            "^" + Pattern.quote(MediaService.URL_PREFIX) + "([0-9a-f]{32})$");

    private static final Pattern EMBEDDED_URL = Pattern.compile(
            Pattern.quote(MediaService.URL_PREFIX) + "([0-9a-f]{32})(?![0-9A-Fa-f])");

    private MediaUrls() {
    }

    /**
     * @return the storage key when the value is exactly a local media URL, otherwise {@code null}
     */
    public static String keyFromExactUrl(String value) {
        if (value == null) {
            return null;
        }
        Matcher matcher = EXACT_URL.matcher(value);
        return matcher.matches() ? matcher.group(1) : null;
    }

    /**
     * Extracts distinct local media storage keys embedded anywhere in the given texts.
     */
    public static Set<String> extractKeys(CharSequence... texts) {
        Set<String> keys = new LinkedHashSet<>();
        if (texts == null) {
            return keys;
        }
        for (CharSequence text : texts) {
            if (text == null) {
                continue;
            }
            Matcher matcher = EMBEDDED_URL.matcher(text);
            while (matcher.find()) {
                keys.add(matcher.group(1));
            }
        }
        return keys;
    }
}
