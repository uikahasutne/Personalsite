package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.personalsite.blog.BlogServerApplication;
import com.personalsite.blog.support.LocalTestEnvironment;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Duration;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Boots the application twice against the same isolated database and temporary media storage
 * directory: V4 is applied exactly once and settings saved before restart survive with their
 * revision, allowing the next optimistic update to succeed. The original settings row is
 * restored afterwards.
 */
class SettingsRestartIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    private static final Path STORAGE_DIR = createTempStorageDir();
    private static final String SELECT_SETTINGS = "SELECT revision, name, logo, avatar, signature, "
            + "backgrounds, accent, font, opacity, blur, motion, particles, navigation, modules, "
            + "socials, footer, player, seo, announcement, updated_at FROM site_setting WHERE id = 1";

    @AfterAll
    static void removeTempStorageDir() {
        try (var walk = Files.walk(STORAGE_DIR)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Best-effort cleanup of the temporary storage directory.
                }
            });
        } catch (IOException ignored) {
            // Best-effort cleanup of the temporary storage directory.
        }
    }

    @Test
    void settingsSurviveRestartAndV4IsAppliedOnce() throws Exception {
        Map<String, String> env = LocalTestEnvironment.load();
        Object[] original = null;
        try {
            long savedRevision;
            String savedName = "重启保留名称-" + System.nanoTime();
            String savedAnnouncement = "重启保留公告";
            try (ConfigurableApplicationContext first = start(env)) {
                int port = port(first);
                JdbcTemplate jdbc = first.getBean(JdbcTemplate.class);
                assertEquals(1, count(jdbc,
                        "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '4' AND success = 1"),
                        "V4 recorded exactly once on first boot");
                assertEquals(13, count(jdbc,
                        "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1"),
                        "V1-V13 successful migrations");
                original = jdbc.queryForObject(SELECT_SETTINGS,
                        (rs, rowNum) -> new Object[]{
                                rs.getLong("revision"), rs.getString("name"), rs.getString("logo"),
                                rs.getString("avatar"), rs.getString("signature"), rs.getString("backgrounds"),
                                rs.getString("accent"), rs.getString("font"), rs.getInt("opacity"),
                                rs.getInt("blur"), rs.getBoolean("motion"), rs.getBoolean("particles"),
                                rs.getString("navigation"), rs.getString("modules"), rs.getString("socials"),
                                rs.getString("footer"), rs.getString("player"), rs.getString("seo"),
                                rs.getString("announcement"), rs.getTimestamp("updated_at")});
                assertNotNull(original, "seeded settings row exists");
                long currentRevision = ((Number) original[0]).longValue();

                JsonNode current = JSON.readTree(get(port, "/api/v1/settings").body());
                assertEquals(currentRevision, current.path("revision").asLong(), "GET exposes current revision");
                String token = login(port, env);
                ObjectNode payload = (ObjectNode) current.deepCopy();
                payload.put("name", savedName);
                payload.put("signature", "重启后的签名");
                payload.put("announcement", savedAnnouncement);
                payload.put("opacity", 66);
                payload.put("motion", false);
                payload.set("socials", JSON.readTree(
                        "[{\"label\":\"Blog\",\"url\":\"https://example.com/blog\"}]"));
                payload.set("player", JSON.readTree("{\"enabled\":false,\"volume\":25}"));
                payload.set("seo", JSON.readTree("{\"title\":\"重启 SEO\",\"description\":\"重启描述\"}"));
                HttpResponse<byte[]> putResponse = put(port, token, "/api/v1/admin/settings", payload);
                assertEquals(200, putResponse.statusCode(), "save settings status");
                JsonNode saved = JSON.readTree(putResponse.body());
                savedRevision = saved.path("revision").asLong();
                assertEquals(currentRevision + 1, savedRevision, "revision incremented on save");
                assertEquals(savedName, saved.path("name").asText());
            }

            try (ConfigurableApplicationContext second = start(env)) {
                int port = port(second);
                JdbcTemplate jdbc = second.getBean(JdbcTemplate.class);
                assertEquals(1, count(jdbc,
                        "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '4' AND success = 1"),
                        "V4 not reapplied after restart");
                assertEquals(13, count(jdbc,
                        "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1"),
                        "still exactly V1-V13 after restart");

                HttpResponse<byte[]> persistedResponse = get(port, "/api/v1/settings");
                assertEquals(200, persistedResponse.statusCode(), "public settings after restart");
                JsonNode persisted = JSON.readTree(persistedResponse.body());
                assertEquals(savedRevision, persisted.path("revision").asLong(), "revision persisted");
                assertEquals(savedName, persisted.path("name").asText(), "name persisted");
                assertEquals("重启后的签名", persisted.path("signature").asText());
                assertEquals(savedAnnouncement, persisted.path("announcement").asText());
                assertEquals(66, persisted.path("opacity").asInt());
                assertEquals(1, persisted.path("socials").size());
                assertEquals("https://example.com/blog", persisted.path("socials").get(0).path("url").asText());
                assertEquals(25, persisted.path("player").path("volume").asInt());
                assertFalse(persisted.path("motion").asBoolean());
                assertEquals("重启 SEO", persisted.path("seo").path("title").asText());

                String token = login(port, env);
                ObjectNode next = (ObjectNode) persisted.deepCopy();
                next.put("name", "重启后再次保存");
                HttpResponse<byte[]> nextResponse = put(port, token, "/api/v1/admin/settings", next);
                assertEquals(200, nextResponse.statusCode(), "second save after restart succeeds");
                JsonNode updated = JSON.readTree(nextResponse.body());
                assertEquals(savedRevision + 1, updated.path("revision").asLong());
                assertEquals("重启后再次保存", updated.path("name").asText());
            }
        } finally {
            if (original != null) {
                restoreOriginal(env, original);
            }
        }
    }

    private ConfigurableApplicationContext start(Map<String, String> env) {
        Map<String, Object> properties = new LinkedHashMap<>(env);
        return new SpringApplicationBuilder(BlogServerApplication.class)
                .web(WebApplicationType.SERVLET)
                .initializers(context -> context.getEnvironment().getPropertySources()
                        .addFirst(new MapPropertySource("localTestEnvironment", properties)))
                .run("--server.port=0",
                        "--app.auth.rate-limit.max-attempts=1000",
                        "--app.media.storage-dir=" + STORAGE_DIR);
    }

    private static int port(ConfigurableApplicationContext context) {
        return ((ServletWebServerApplicationContext) context).getWebServer().getPort();
    }

    private static int count(JdbcTemplate jdbc, String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }

    private static String login(int port, Map<String, String> env) throws Exception {
        String payload = JSON.writeValueAsString(Map.of(
                "username", env.get("ADMIN_USERNAME"),
                "password", env.get("ADMIN_PASSWORD")));
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + port + "/api/v1/admin/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .build();
        HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(200, response.statusCode(), "login status");
        String token = JSON.readTree(response.body()).path("accessToken").asText();
        assertFalse(token.isBlank());
        return token;
    }

    private static HttpResponse<byte[]> get(int port, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(
                URI.create("http://127.0.0.1:" + port + path)).GET().build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
    }

    private static HttpResponse<byte[]> put(int port, String token, String path, JsonNode body) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "application/json")
                .PUT(HttpRequest.BodyPublishers.ofString(JSON.writeValueAsString(body), StandardCharsets.UTF_8))
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
    }

    private static void restoreOriginal(Map<String, String> env, Object[] values) {
        try (Connection connection = DriverManager.getConnection(
                env.get("DB_URL"), env.get("DB_USER"), env.get("DB_PASSWORD"));
             PreparedStatement statement = connection.prepareStatement(
                     "UPDATE site_setting SET revision = ?, name = ?, logo = ?, avatar = ?, "
                             + "signature = ?, backgrounds = ?, accent = ?, font = ?, opacity = ?, blur = ?, "
                             + "motion = ?, particles = ?, navigation = ?, modules = ?, socials = ?, "
                             + "footer = ?, player = ?, seo = ?, announcement = ?, updated_at = ? WHERE id = 1")) {
            for (int i = 0; i < values.length; i++) {
                Object value = values[i];
                if (value instanceof Timestamp timestamp) {
                    statement.setTimestamp(i + 1, timestamp);
                } else {
                    statement.setObject(i + 1, value);
                }
            }
            statement.executeUpdate();
        } catch (Exception ignored) {
            // Best-effort restoration of the shared test database row.
        }
    }

    private static Path createTempStorageDir() {
        try {
            return Files.createTempDirectory("t07s-settings-restart-");
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to create temp media storage dir", ex);
        }
    }
}
