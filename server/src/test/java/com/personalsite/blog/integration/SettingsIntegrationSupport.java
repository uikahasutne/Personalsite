package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Shared support for real-HTTP settings tests. Snapshots the single site_setting row before
 * each test and restores it afterwards so the shared isolated database keeps its original
 * configuration (including revision) for other tests.
 */
abstract class SettingsIntegrationSupport extends MediaIntegrationSupport {

    protected static final String PUBLIC_SETTINGS = "/api/v1/settings";
    protected static final String ADMIN_SETTINGS = "/api/v1/admin/settings";

    protected static final Set<String> SETTINGS_FIELDS = Set.of(
            "revision", "name", "logo", "avatar", "signature", "backgrounds", "accent", "font",
            "opacity", "blur", "motion", "particles", "navigation", "modules", "socials",
            "footer", "player", "seo", "announcement", "studio");

    @Autowired
    protected ObjectMapper objectMapper;

    private static final Path STORAGE_DIR = createTempStorageDir();

    private SettingsSnapshot originalSettings;

    @DynamicPropertySource
    static void settingsMediaStorageProperties(DynamicPropertyRegistry registry) {
        registry.add("app.media.storage-dir", STORAGE_DIR::toString);
    }

    @AfterAll
    static void removeSettingsTempStorageDir() {
        try (var walk = Files.walk(STORAGE_DIR)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Best-effort cleanup of the class temp directory.
                }
            });
        } catch (IOException ignored) {
            // Best-effort cleanup of the class temp directory.
        }
    }

    private static Path createTempStorageDir() {
        try {
            return Files.createTempDirectory("t07s-settings-it-");
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to create temp media storage dir", ex);
        }
    }

    record SettingsSnapshot(long revision, String name, String logo, String avatar, String signature,
                            String backgrounds, String accent, String font, int opacity, int blur,
                            boolean motion, boolean particles, String navigation, String modules,
                            String socials, String footer, String player, String seo,
                            String announcement, String studio, LocalDateTime updatedAt) {
    }

    @BeforeEach
    void snapshotSettings() {
        originalSettings = jdbcTemplate.queryForObject(
                "SELECT revision, name, logo, avatar, signature, backgrounds, accent, font, "
                        + "opacity, blur, motion, particles, navigation, modules, socials, footer, "
                        + "player, seo, announcement, studio, updated_at FROM site_setting WHERE id = 1",
                (rs, rowNum) -> new SettingsSnapshot(
                        rs.getLong("revision"),
                        rs.getString("name"),
                        rs.getString("logo"),
                        rs.getString("avatar"),
                        rs.getString("signature"),
                        rs.getString("backgrounds"),
                        rs.getString("accent"),
                        rs.getString("font"),
                        rs.getInt("opacity"),
                        rs.getInt("blur"),
                        rs.getBoolean("motion"),
                        rs.getBoolean("particles"),
                        rs.getString("navigation"),
                        rs.getString("modules"),
                        rs.getString("socials"),
                        rs.getString("footer"),
                        rs.getString("player"),
                        rs.getString("seo"),
                        rs.getString("announcement"), rs.getString("studio"),
                        rs.getObject("updated_at", LocalDateTime.class)));
        assertNotNull(originalSettings, "seeded site_setting row exists");
    }

    @AfterEach
    void restoreSettings() {
        if (originalSettings == null) {
            return;
        }
        jdbcTemplate.update(
                "UPDATE site_setting SET revision = ?, name = ?, logo = ?, avatar = ?, "
                        + "signature = ?, backgrounds = ?, accent = ?, font = ?, opacity = ?, blur = ?, "
                        + "motion = ?, particles = ?, navigation = ?, modules = ?, socials = ?, "
                        + "footer = ?, player = ?, seo = ?, announcement = ?, studio = ?, updated_at = ? WHERE id = 1",
                originalSettings.revision(), originalSettings.name(), originalSettings.logo(),
                originalSettings.avatar(), originalSettings.signature(), originalSettings.backgrounds(),
                originalSettings.accent(), originalSettings.font(), originalSettings.opacity(),
                originalSettings.blur(), originalSettings.motion(), originalSettings.particles(),
                originalSettings.navigation(), originalSettings.modules(), originalSettings.socials(),
                originalSettings.footer(), originalSettings.player(), originalSettings.seo(),
                originalSettings.announcement(), originalSettings.studio(), originalSettings.updatedAt());
    }

    protected JsonNode currentSettings() {
        ResponseEntity<JsonNode> response = getJson(PUBLIC_SETTINGS, null);
        assertEquals(200, response.getStatusCode().value(), "public settings status");
        assertNotNull(response.getBody(), "public settings body");
        return response.getBody();
    }

    protected ObjectNode editablePayload(JsonNode current) {
        ObjectNode copy = (ObjectNode) current.deepCopy();
        copy.remove("revision");
        copy.put("revision", current.path("revision").asLong());
        return copy;
    }

    protected ResponseEntity<JsonNode> putSettings(ObjectNode payload, String token) {
        return putJson(ADMIN_SETTINGS, payload, token);
    }

    protected ResponseEntity<JsonNode> putSettingsWithLanguage(ObjectNode payload, String token, String language) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        if (language != null) {
            headers.set(HttpHeaders.ACCEPT_LANGUAGE, language);
        }
        return rest.exchange(URI.create(rootUri() + ADMIN_SETTINGS), HttpMethod.PUT,
                new HttpEntity<>(payload, headers), JsonNode.class);
    }

    protected JsonNode putSettingsOk(ObjectNode payload) {
        ResponseEntity<JsonNode> response = putSettings(payload, adminToken);
        assertEquals(200, response.getStatusCode().value(), "save settings status");
        assertNotNull(response.getBody(), "save settings body");
        return response.getBody();
    }

    protected static void assertSettingsShape(JsonNode settings) {
        assertEquals(SETTINGS_FIELDS, fieldNames(settings), "SiteSettings field names");
        assertNotNull(settings.get("revision"));
        assertTrueArray(settings.get("navigation"), "navigation");
        assertTrueArray(settings.get("modules"), "modules");
        assertTrueArray(settings.get("socials"), "socials");
        assertTrueObject(settings.get("backgrounds"), "backgrounds");
        assertTrueObject(settings.get("player"), "player");
        assertTrueObject(settings.get("seo"), "seo");
    }

    private static void assertTrueArray(JsonNode node, String name) {
        assertEquals(true, node != null && node.isArray(), name + " is an array");
    }

    private static void assertTrueObject(JsonNode node, String name) {
        assertEquals(true, node != null && node.isObject(), name + " is an object");
    }

    protected static List<String> textList(JsonNode arrayNode) {
        List<String> values = new java.util.ArrayList<>();
        arrayNode.forEach(item -> values.add(item.asText()));
        return values;
    }
}
