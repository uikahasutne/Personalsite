package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalsite.blog.BlogServerApplication;
import com.personalsite.blog.support.LocalTestEnvironment;
import com.personalsite.blog.support.MediaFixtures;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.ByteArrayOutputStream;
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
import java.time.Duration;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Boots the application twice against the same isolated database and the same temporary media
 * storage directory: uploaded media metadata, normalized file and V3 migration survive restart,
 * and deleting after restart removes both metadata and payload.
 */
class MediaRestartIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();
    private static final Path STORAGE_DIR = createTempStorageDir();

    @AfterAll
    static void removeTempStorageDir() {
        try (var walk = Files.walk(STORAGE_DIR)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Best-effort cleanup of temp storage directory.
                }
            });
        } catch (IOException ignored) {
            // Best-effort cleanup of temp storage directory.
        }
    }

    @Test
    void mediaSurvivesRestartAndDeleteRemovesPayloadAndMetadata() throws Exception {
        Map<String, String> env = LocalTestEnvironment.load();
        String originalName = "t07m-restart-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10) + ".png";
        String mediaId = null;
        String mediaKey = null;
        byte[] original = MediaFixtures.pngWithTextChunk(3, 2, "T07M-RESTART-META");
        byte[] normalizedBeforeRestart = null;
        try {
            try (ConfigurableApplicationContext first = start(env)) {
                int port = port(first);
                JdbcTemplate jdbc = first.getBean(JdbcTemplate.class);
                assertEquals(1, count(jdbc,
                        "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '3' AND success = 1"),
                        "V3 recorded exactly once on first boot");
                assertEquals(0, count(jdbc,
                        "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 0"),
                        "no failed migrations");
                String token = login(port, env);
                HttpResponse<byte[]> uploadResponse = upload(port, token, originalName, original);
                assertEquals(201, uploadResponse.statusCode(), "upload status");
                JsonNode media = JSON.readTree(uploadResponse.body());
                mediaId = media.path("id").asText();
                mediaKey = media.path("url").asText().substring("/api/v1/media/".length());
                assertTrue(mediaKey.matches("[0-9a-f]{32}"), "media key shape");
                assertEquals("image/png", media.path("mimeType").asText());
                HttpResponse<byte[]> firstPublic = get(port, "/api/v1/media/" + mediaKey);
                assertEquals(200, firstPublic.statusCode(), "public media before restart");
                normalizedBeforeRestart = firstPublic.body();
            }

            try (ConfigurableApplicationContext second = start(env)) {
                int port = port(second);
                JdbcTemplate jdbc = second.getBean(JdbcTemplate.class);
                assertEquals(1, count(jdbc,
                        "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '3' AND success = 1"),
                        "V3 not reapplied after restart");
                assertEquals(1, count(jdbc,
                        "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema = DATABASE() "
                                + "AND table_name = 'media' AND table_type = 'BASE TABLE'"),
                        "media table exists after restart");

                HttpResponse<byte[]> publicResponse = get(port, "/api/v1/media/" + mediaKey);
                assertEquals(200, publicResponse.statusCode(), "media public after restart");
                assertTrue(publicResponse.headers().firstValue("content-type").orElse("").startsWith("image/png"));
                assertArrayEquals(normalizedBeforeRestart, publicResponse.body(),
                        "normalized media bytes persisted across restart");

                String secondToken = login(port, env);
                HttpResponse<byte[]> listResponse = get(port,
                        "/api/v1/admin/media?q=" + java.net.URLEncoder.encode(originalName, StandardCharsets.UTF_8),
                        secondToken);
                assertEquals(200, listResponse.statusCode(), "admin list after restart");
                JsonNode list = JSON.readTree(listResponse.body());
                assertEquals(1, list.path("total").asInt(), "media metadata persisted");
                JsonNode item = list.path("items").get(0);
                assertEquals(mediaId, item.path("id").asText());
                assertEquals(originalName, item.path("originalName").asText());

                HttpResponse<byte[]> deleteResponse = delete(port, secondToken, "/api/v1/admin/media/" + mediaId);
                assertEquals(204, deleteResponse.statusCode(), "delete after restart");
                assertEquals(404, get(port, "/api/v1/media/" + mediaKey).statusCode(),
                        "deleted media is no longer public");
                assertEquals(0, count(jdbc, "SELECT COUNT(*) FROM media WHERE storage_key = '" + mediaKey + "'"),
                        "metadata removed");
                assertTrue(Files.notExists(STORAGE_DIR.resolve(mediaKey.substring(0, 2)).resolve(mediaKey)),
                        "stored payload removed");
                mediaId = null;
            }
        } finally {
            if (mediaId != null) {
                deleteOwnRow(env, originalName);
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
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/admin/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .build();
        HttpResponse<byte[]> response = HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
        assertEquals(200, response.statusCode(), "login status");
        String token = JSON.readTree(response.body()).path("accessToken").asText();
        assertFalse(token.isBlank());
        return token;
    }

    private static HttpResponse<byte[]> upload(int port, String token, String filename, byte[] bytes) throws Exception {
        String boundary = "----t07mBoundary" + UUID.randomUUID().toString().replace("-", "");
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n")
                .getBytes(StandardCharsets.UTF_8));
        body.write("Content-Type: image/png\r\n\r\n".getBytes(StandardCharsets.UTF_8));
        body.write(bytes);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(
                        URI.create("http://127.0.0.1:" + port + "/api/v1/admin/media"))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
    }

    private static HttpResponse<byte[]> get(int port, String path) throws Exception {
        return get(port, path, null);
    }

    private static HttpResponse<byte[]> get(int port, String path, String token) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).GET();
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private static HttpResponse<byte[]> delete(int port, String token, String path) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Authorization", "Bearer " + token)
                .DELETE()
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
    }

    private static void deleteOwnRow(Map<String, String> env, String originalName) {
        try (Connection connection = DriverManager.getConnection(
                env.get("DB_URL"), env.get("DB_USER"), env.get("DB_PASSWORD"));
             PreparedStatement statement = connection.prepareStatement(
                     "DELETE FROM media WHERE original_name = ?")) {
            statement.setString(1, originalName);
            statement.executeUpdate();
        } catch (Exception ignored) {
            // Best-effort cleanup of this test's own row.
        }
    }

    private static Path createTempStorageDir() {
        try {
            return Files.createTempDirectory("t07m-media-restart-");
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to create temp media storage dir", ex);
        }
    }
}
