package com.personalsite.blog.settings.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.common.web.RequestParams;
import com.personalsite.blog.media.service.MediaUrls;
import com.personalsite.blog.settings.dto.PlayerSettings;
import com.personalsite.blog.settings.dto.SeoSettings;
import com.personalsite.blog.settings.dto.SiteSettings;
import com.personalsite.blog.settings.dto.SocialLink;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Strict validation for the complete settings object (BACKOFFICE / T07S).
 *
 * Every unknown or missing field, wrong JSON type, duplicate/unknown navigation or module,
 * out-of-range number, invalid social URL or non-local media reference is rejected with the
 * unified 400 VALIDATION_ERROR. No partial state is returned or persisted.
 */
public final class SettingsValidator {

    public static final Set<String> NAVIGATION_VALUES = Set.of(
            "home", "articles", "categories", "tags", "archives",
            "moments", "music", "games", "albums", "projects", "about", "links", "guestbook");

    public static final Set<String> MODULE_VALUES = Set.of(
            "latest", "categories", "archives", "moments", "collections");

    public static final Set<String> BACKGROUND_KEYS;

    static {
        Set<String> keys = new LinkedHashSet<>(NAVIGATION_VALUES);
        keys.add("articleDetail");
        keys.add("notes");
        BACKGROUND_KEYS = Set.copyOf(keys);
    }

    private static final Set<String> TOP_LEVEL_FIELDS = Set.of(
            "revision", "name", "logo", "avatar", "signature", "backgrounds", "accent", "font",
            "opacity", "blur", "motion", "particles", "navigation", "modules", "socials",
            "footer", "player", "seo", "announcement");

    private static final Set<String> SOCIAL_FIELDS = Set.of("label", "url");
    private static final Set<String> PLAYER_FIELDS = Set.of("enabled", "volume");
    private static final Set<String> SEO_FIELDS = Set.of("title", "description");
    private static final Set<String> FONTS = Set.of("system", "serif", "sans");

    private static final Pattern ACCENT_PATTERN = Pattern.compile("^#[0-9A-Fa-f]{6}$");
    private static final int MAX_NAME = 40;
    private static final int MAX_SIGNATURE = 200;
    private static final int MAX_FOOTER = 200;
    private static final int MAX_ANNOUNCEMENT = 500;
    private static final int MAX_SEO_TITLE = 100;
    private static final int MAX_SEO_DESCRIPTION = 300;
    private static final int MAX_SOCIALS = 10;
    private static final int MAX_SOCIAL_LABEL = 40;
    private static final int MAX_SOCIAL_URL = 500;

    private SettingsValidator() {
    }

    public record ValidatedSettings(
            long revision,
            String name,
            String logo,
            String avatar,
            String signature,
            Map<String, String> backgrounds,
            String accent,
            String font,
            int opacity,
            int blur,
            boolean motion,
            boolean particles,
            List<String> navigation,
            List<String> modules,
            List<SocialLink> socials,
            String footer,
            PlayerSettings player,
            SeoSettings seo,
            String announcement,
            JsonNode studio,
            Set<String> referencedMediaKeys
    ) {
        public SiteSettings toView() {
            return new SiteSettings(revision, name, logo, avatar, signature, backgrounds, accent, font,
                    opacity, blur, motion, particles, navigation, modules, socials, footer, player, seo,
                    announcement, studio);
        }
    }

    public static ValidatedSettings validate(JsonNode root) {
        Set<String> fields = new LinkedHashSet<>(TOP_LEVEL_FIELDS);
        JsonNode studio = root == null ? null : root.get("studio");
        if (studio != null) fields.add("studio");
        requireExactFields(root, fields);
        if (studio != null && studio.isNull()) studio = null;
        if (studio != null) validateStudio(studio);

        long revision = requireRevision(root);
        String name = requireText(root, "name").strip();
        if (name.isEmpty() || RequestParams.charCount(name) > MAX_NAME) {
            throw ApiException.validation();
        }

        Set<String> mediaKeys = new LinkedHashSet<>();
        String logo = validateMediaValue(root, "logo", mediaKeys);
        String avatar = validateMediaValue(root, "avatar", mediaKeys);
        String signature = requireMaxText(root, "signature", MAX_SIGNATURE);
        Map<String, String> backgrounds = validateBackgrounds(root, mediaKeys);
        String accent = requireText(root, "accent");
        if (!ACCENT_PATTERN.matcher(accent).matches()) {
            throw ApiException.validation();
        }
        String font = requireText(root, "font");
        if (!FONTS.contains(font)) {
            throw ApiException.validation();
        }
        int opacity = requireInt(root, "opacity", 40, 100);
        int blur = requireInt(root, "blur", 0, 32);
        boolean motion = requireBoolean(root, "motion");
        boolean particles = requireBoolean(root, "particles");
        List<String> navigation = validateNavigation(root);
        List<String> modules = validateModules(root);
        List<SocialLink> socials = validateSocials(root);
        String footer = requireMaxText(root, "footer", MAX_FOOTER);
        PlayerSettings player = validatePlayer(root);
        SeoSettings seo = validateSeo(root);
        String announcement = requireMaxText(root, "announcement", MAX_ANNOUNCEMENT);

        return new ValidatedSettings(revision, name, logo, avatar, signature, backgrounds, accent, font,
                opacity, blur, motion, particles, navigation, modules, socials, footer, player, seo,
                announcement, studio, Set.copyOf(mediaKeys));
    }

    private static void validateStudio(JsonNode node) {
        requireExactFields(node, Set.of("title", "button", "url", "sparkle", "size", "width",
                "leading", "numbers", "progress", "nav", "theme"));
        requireMaxText(node, "title", 60);
        String button = requireMaxText(node, "button", 40).strip();
        String url = requireMaxText(node, "url", 500);
        if (button.isEmpty() != url.isEmpty() || (!url.isEmpty() && !isValidSocialUrl(url)
                && !url.matches("/d(/[a-z]+)?"))) throw ApiException.validation();
        requireBoolean(node, "sparkle");
        requireBoolean(node, "numbers");
        requireBoolean(node, "progress");
        requireInt(node, "size", 15, 23);
        requireInt(node, "width", 560, 900);
        requireInt(node, "leading", 150, 240);
        if (!Set.of("system", "light", "dark", "time").contains(requireText(node,"theme")))
            throw ApiException.validation();
        JsonNode nav = node.get("nav");
        Set<String> seen = new LinkedHashSet<>();
        if (nav == null || !nav.isArray()) throw ApiException.validation();
        for (JsonNode item : nav) {
            if (!item.isTextual() || !Set.of("home","articles","notes","life","projects","about","community")
                    .contains(item.textValue()) || !seen.add(item.textValue())) throw ApiException.validation();
        }
        if (!seen.contains("home")) throw ApiException.validation();
    }

    private static long requireRevision(JsonNode root) {
        JsonNode node = root.get("revision");
        if (node == null || !node.isIntegralNumber() || !node.canConvertToLong()) {
            throw ApiException.validation();
        }
        long revision = node.longValue();
        if (revision < 0) {
            throw ApiException.validation();
        }
        return revision;
    }

    private static String validateMediaValue(JsonNode root, String field, Set<String> mediaKeys) {
        String value = requireText(root, field);
        if (value.isEmpty()) {
            return value;
        }
        String key = MediaUrls.keyFromExactUrl(value);
        if (key == null) {
            throw ApiException.validation();
        }
        mediaKeys.add(key);
        return value;
    }

    private static Map<String, String> validateBackgrounds(JsonNode root, Set<String> mediaKeys) {
        JsonNode node = root.get("backgrounds");
        if (node == null || !node.isObject()) {
            throw ApiException.validation();
        }
        Map<String, String> result = new LinkedHashMap<>();
        Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> entry = fields.next();
            String key = entry.getKey();
            if (!BACKGROUND_KEYS.contains(key)) {
                throw ApiException.validation();
            }
            JsonNode valueNode = entry.getValue();
            if (!valueNode.isTextual()) {
                throw ApiException.validation();
            }
            String value = valueNode.textValue();
            if (!value.isEmpty()) {
                String mediaKey = MediaUrls.keyFromExactUrl(value);
                if (mediaKey == null) {
                    throw ApiException.validation();
                }
                mediaKeys.add(mediaKey);
            }
            result.put(key, value);
        }
        return result;
    }

    private static List<String> validateNavigation(JsonNode root) {
        JsonNode node = root.get("navigation");
        if (node == null || !node.isArray()) {
            throw ApiException.validation();
        }
        List<String> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (JsonNode item : node) {
            if (!item.isTextual()) {
                throw ApiException.validation();
            }
            String value = item.textValue();
            if (!NAVIGATION_VALUES.contains(value) || !seen.add(value)) {
                throw ApiException.validation();
            }
            result.add(value);
        }
        if (!seen.contains("home")) {
            throw ApiException.validation();
        }
        return List.copyOf(result);
    }

    private static List<String> validateModules(JsonNode root) {
        JsonNode node = root.get("modules");
        if (node == null || !node.isArray()) {
            throw ApiException.validation();
        }
        List<String> result = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (JsonNode item : node) {
            if (!item.isTextual()) {
                throw ApiException.validation();
            }
            String value = item.textValue();
            if (!MODULE_VALUES.contains(value) || !seen.add(value)) {
                throw ApiException.validation();
            }
            result.add(value);
        }
        return List.copyOf(result);
    }

    private static List<SocialLink> validateSocials(JsonNode root) {
        JsonNode node = root.get("socials");
        if (node == null || !node.isArray() || node.size() > MAX_SOCIALS) {
            throw ApiException.validation();
        }
        List<SocialLink> result = new ArrayList<>();
        for (JsonNode item : node) {
            requireExactFields(item, SOCIAL_FIELDS);
            String label = requireText(item, "label").strip();
            int labelLength = RequestParams.charCount(label);
            if (labelLength < 1 || labelLength > MAX_SOCIAL_LABEL) {
                throw ApiException.validation();
            }
            String url = requireText(item, "url");
            if (!isValidSocialUrl(url)) {
                throw ApiException.validation();
            }
            result.add(new SocialLink(label, url));
        }
        return List.copyOf(result);
    }

    private static boolean isValidSocialUrl(String url) {
        if (url == null || url.isEmpty() || RequestParams.charCount(url) > MAX_SOCIAL_URL) {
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
        if (!uri.isAbsolute()) {
            return false;
        }
        if (uri.getScheme() == null || !"https".equalsIgnoreCase(uri.getScheme())) {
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

    private static PlayerSettings validatePlayer(JsonNode root) {
        JsonNode player = root.get("player");
        requireExactFields(player, PLAYER_FIELDS);
        boolean enabled = requireBoolean(player, "enabled");
        int volume = requireInt(player, "volume", 0, 100);
        return new PlayerSettings(enabled, volume);
    }

    private static SeoSettings validateSeo(JsonNode root) {
        JsonNode seo = root.get("seo");
        requireExactFields(seo, SEO_FIELDS);
        String title = requireMaxText(seo, "title", MAX_SEO_TITLE);
        String description = requireMaxText(seo, "description", MAX_SEO_DESCRIPTION);
        return new SeoSettings(title, description);
    }

    private static void requireExactFields(JsonNode node, Set<String> expected) {
        if (node == null || !node.isObject()) {
            throw ApiException.validation();
        }
        Set<String> actual = new HashSet<>();
        Iterator<String> names = node.fieldNames();
        while (names.hasNext()) {
            actual.add(names.next());
        }
        if (actual.size() != node.size() || !actual.equals(expected)) {
            throw ApiException.validation();
        }
    }

    private static String requireText(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isTextual()) {
            throw ApiException.validation();
        }
        return value.textValue();
    }

    private static String requireMaxText(JsonNode node, String field, int maxChars) {
        String value = requireText(node, field);
        if (RequestParams.charCount(value) > maxChars) {
            throw ApiException.validation();
        }
        return value;
    }

    private static int requireInt(JsonNode node, String field, int min, int max) {
        JsonNode value = node.get(field);
        if (value == null || !value.isIntegralNumber() || !value.canConvertToInt()) {
            throw ApiException.validation();
        }
        int result = value.intValue();
        if (result < min || result > max) {
            throw ApiException.validation();
        }
        return result;
    }

    private static boolean requireBoolean(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isBoolean()) {
            throw ApiException.validation();
        }
        return value.booleanValue();
    }
}
