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

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Boots the application twice against the same isolated database and temporary media storage:
 * V5 is applied exactly once; feature rows (moment/music/game/album/photo/project/profile)
 * created and edited before restart survive with the same ids and public visibility, and the
 * media reference protection still applies after restart. All created rows and the profile
 * snapshot are removed/restored afterwards.
 */
class FeatureRestartIntegrationTest {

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
    void featureModulesSurviveRestartAndV5IsAppliedOnce() throws Exception {
        Map<String, String> env = LocalTestEnvironment.load();
        String prefix = "T08B-restart-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10) + "-";
        Object[] originalProfile = null;
        try (ConfigurableApplicationContext first = start(env)) {
            int port = port(first);
            JdbcTemplate jdbc = first.getBean(JdbcTemplate.class);
            assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '5' AND success = 1"),
                    "V5 recorded exactly once on first boot");
            assertEquals(0, count(jdbc, "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 0"),
                    "no failed migrations");
            originalProfile = jdbc.queryForObject(
                    "SELECT intro, avatar, socials, tech_stack FROM profile WHERE id = 1",
                    (rs, rowNum) -> new Object[]{rs.getString("intro"), rs.getString("avatar"),
                            rs.getString("socials"), rs.getString("tech_stack")});
            assertNotNull(originalProfile, "profile seed row exists");

            String token = login(port, env);
            HttpResponse<byte[]> upload = upload(port, token, "t08b-restart-" + prefix + ".png",
                    MediaFixtures.png(5, 3, java.awt.Color.MAGENTA));
            assertEquals(201, upload.statusCode(), "media upload for restart test");
            JsonNode media = JSON.readTree(upload.body());
            String mediaId = media.path("id").asText();
            String mediaUrl = media.path("url").asText();

            JsonNode moment = sendJson(port, "POST", "/api/v1/admin/moments", token,
                    JSON.writeValueAsString(JSON.createObjectNode().put("text", prefix + "moment").put("sortOrder", 2).put("published", true)
                            .set("images", JSON.createArrayNode().add(mediaUrl))), 201);
            String momentId = moment.path("id").asText();
            assertFalse(moment.path("publishedAt").isNull());
            sendJson(port, "PUT", "/api/v1/admin/moments/" + momentId, token,
                    JSON.writeValueAsString(JSON.createObjectNode().put("text", prefix + "moment-v2").put("sortOrder", 5).put("published", true)
                            .set("images", JSON.createArrayNode())), 200);

            JsonNode music = sendJson(port, "POST", "/api/v1/admin/music", token,
                    "{\"title\":\"" + prefix + "song\",\"artist\":\"artist\",\"album\":\"album\",\"cover\":\"\" ,"
                            + "\"audioUrl\":\"https://media.example.test/song.mp3\",\"externalUrl\":\"\",\"sortOrder\":1,\"published\":true}", 201);
            String musicId = music.path("id").asText();

            JsonNode game = sendJson(port, "POST", "/api/v1/admin/games", token,
                    "{\"title\":\"" + prefix + "game\",\"cover\":\"" + mediaUrl + "\",\"description\":\"d\",\"playStatus\":\"COMPLETED\","
                            + "\"rating\":9.5,\"hours\":42.5,\"review\":\"r\",\"steamAppId\":\"400\",\"sortOrder\":0,\"published\":true}", 201);
            String gameId = game.path("id").asText();

            JsonNode album = sendJson(port, "POST", "/api/v1/admin/albums", token,
                    "{\"title\":\"" + prefix + "album\",\"description\":\"desc\",\"cover\":\"\",\"sortOrder\":0,\"published\":true}", 201);
            String albumId = album.path("id").asText();
            JsonNode photo = sendJson(port, "POST", "/api/v1/admin/photos", token,
                    "{\"albumId\":\"" + albumId + "\",\"image\":\"" + mediaUrl + "\",\"caption\":\"cap\",\"sortOrder\":0,\"published\":true}", 201);
            String photoId = photo.path("id").asText();
            assertEquals(5, photo.path("width").asInt());
            assertEquals(3, photo.path("height").asInt());

            JsonNode project = sendJson(port, "POST", "/api/v1/admin/projects", token,
                    "{\"title\":\"" + prefix + "project\",\"cover\":\"\",\"description\":\"\",\"techStack\":[\"Java\",\"Vue\"],"
                            + "\"repoUrl\":\"https://github.com/example/repo\",\"demoUrl\":\"\",\"status\":\"ACTIVE\",\"sortOrder\":0,\"published\":true}", 201);
            String projectId = project.path("id").asText();

            String profileBody = "{\"intro\":\"## " + prefix + "intro\",\"avatar\":\"" + mediaUrl + "\","
                    + "\"socials\":[{\"label\":\"GitHub\",\"url\":\"https://github.com/example\"}],\"techStack\":[\"Java\"]}";
            HttpResponse<byte[]> profileSaved = sendRaw(port, "PUT", "/api/v1/admin/profile", token, profileBody);
            assertEquals(200, profileSaved.statusCode(), "profile save before restart");
            assertTrue(JSON.readTree(profileSaved.body()).path("intro").asText().contains(prefix));

            // Media referenced by the avatar/photo/game cover cannot be deleted before restart.
            HttpResponse<byte[]> blocked = sendRaw(port, "DELETE", "/api/v1/admin/media/" + mediaId, token, null);
            assertEquals(409, blocked.statusCode(), "media in use before restart");

            try (ConfigurableApplicationContext second = start(env)) {
                int port2 = port(second);
                JdbcTemplate jdbc2 = second.getBean(JdbcTemplate.class);
                assertEquals(1, count(jdbc2, "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '5' AND success = 1"),
                        "V5 not reapplied after restart");
                assertEquals(1, count(jdbc2, "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 1 AND version = '4'"),
                        "V4 still applied once");

                // Public reads after restart return the same persisted rows.
                JsonNode publicMoment = getJsonTree(port2, "/api/v1/moments/" + momentId);
                assertEquals(prefix + "moment-v2", publicMoment.path("text").asText());
                assertEquals(5, publicMoment.path("sortOrder").asInt());
                assertEquals(moment.path("publishedAt").asText(), publicMoment.path("publishedAt").asText(),
                        "first publishedAt persisted across restart");
                assertEquals(0, publicMoment.path("images").size(), "edited images persisted (removed)");

                JsonNode publicMusic = getJsonTree(port2, "/api/v1/music/" + musicId);
                assertEquals(prefix + "song", publicMusic.path("title").asText());
                assertEquals("https://media.example.test/song.mp3", publicMusic.path("audioUrl").asText());

                JsonNode publicGame = getJsonTree(port2, "/api/v1/games/" + gameId);
                assertEquals("9.5", publicGame.path("rating").asText());
                assertEquals("42.5", publicGame.path("hours").asText());
                assertEquals("400", publicGame.path("steamAppId").asText());

                JsonNode publicAlbum = getJsonTree(port2, "/api/v1/albums/" + albumId);
                assertEquals(prefix + "album", publicAlbum.path("title").asText());
                JsonNode publicPhoto = getJsonTree(port2, "/api/v1/photos/" + photoId);
                assertEquals(albumId, publicPhoto.path("albumId").asText());
                assertEquals(mediaUrl, publicPhoto.path("image").asText());
                assertEquals(5, publicPhoto.path("width").asInt());
                assertEquals(3, publicPhoto.path("height").asInt());
                assertEquals(1, getJsonTree(port2, "/api/v1/photos?size=100&albumId=" + albumId).path("total").asLong());

                JsonNode publicProject = getJsonTree(port2, "/api/v1/projects/" + projectId);
                assertEquals(2, publicProject.path("techStack").size());
                assertEquals("https://github.com/example/repo", publicProject.path("repoUrl").asText());

                JsonNode publicProfile = getJsonTree(port2, "/api/v1/profile");
                assertEquals("## " + prefix + "intro", publicProfile.path("intro").asText());
                assertEquals(mediaUrl, publicProfile.path("avatar").asText());
                assertEquals(1, publicProfile.path("socials").size());
                assertEquals("Java", publicProfile.path("techStack").get(0).asText());

                // Reference protection still works after restart.
                String token2 = login(port2, env);
                HttpResponse<byte[]> blocked2 = sendRaw(port2, "DELETE", "/api/v1/admin/media/" + mediaId, token2, null);
                assertEquals(409, blocked2.statusCode(), "media in use after restart");
                // Removing references (delete photo & game, clear profile avatar) allows deletion.
                assertEquals(204, sendRaw(port2, "DELETE", "/api/v1/admin/photos/" + photoId, token2, null).statusCode());
                assertEquals(204, sendRaw(port2, "DELETE", "/api/v1/admin/games/" + gameId, token2, null).statusCode());
                assertEquals(200, sendRaw(port2, "PUT", "/api/v1/admin/profile", token2,
                        "{\"intro\":\"\",\"avatar\":\"\",\"socials\":[],\"techStack\":[]}").statusCode());
                assertEquals(204, sendRaw(port2, "DELETE", "/api/v1/admin/media/" + mediaId, token2, null).statusCode(),
                        "unreferenced media deleted after restart");
                HttpResponse<byte[]> missing = sendRaw(port2, "GET", "/api/v1/photos/" + photoId, null, null);
                assertEquals(404, missing.statusCode(), "deleted photo returns 404");
            }
        } finally {
            cleanup(env, prefix, originalProfile);
        }
    }

    private static void cleanup(Map<String, String> env, String prefix, Object[] originalProfile) {
        try (java.sql.Connection connection = java.sql.DriverManager.getConnection(
                env.get("DB_URL"), env.get("DB_USER"), env.get("DB_PASSWORD"))) {
            String like = prefix + "%";
            execute(connection, "DELETE p FROM album_photo p JOIN album a ON a.id = p.album_id WHERE a.title LIKE ?", like);
            execute(connection, "DELETE FROM album WHERE title LIKE ?", like);
            execute(connection, "DELETE FROM moment WHERE text LIKE ?", like);
            execute(connection, "DELETE FROM music WHERE title LIKE ?", like);
            execute(connection, "DELETE FROM game WHERE title LIKE ?", like);
            execute(connection, "DELETE FROM project WHERE title LIKE ?", like);
            if (originalProfile != null) {
                try (java.sql.PreparedStatement ps = connection.prepareStatement(
                        "UPDATE profile SET intro = ?, avatar = ?, socials = ?, tech_stack = ? WHERE id = 1")) {
                    for (int i = 0; i < originalProfile.length; i++) {
                        ps.setObject(i + 1, originalProfile[i]);
                    }
                    ps.executeUpdate();
                }
            }
        } catch (Exception ignored) {
            // Best-effort cleanup of the shared test database.
        }
    }

    private static void execute(java.sql.Connection connection, String sql, String parameter) throws java.sql.SQLException {
        try (java.sql.PreparedStatement ps = connection.prepareStatement(sql)) {
            ps.setString(1, parameter);
            ps.executeUpdate();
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
        HttpResponse<byte[]> response = sendRaw(port, "POST", "/api/v1/admin/auth/login", null, payload);
        assertEquals(200, response.statusCode(), "login status");
        String token = JSON.readTree(response.body()).path("accessToken").asText();
        assertFalse(token.isBlank());
        return token;
    }

    private static HttpResponse<byte[]> sendRaw(int port, String method, String path, String token, String body) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (body != null) {
            builder.header("Content-Type", "application/json");
            builder.method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody());
        }
        return HTTP.send(builder.build(), HttpResponse.BodyHandlers.ofByteArray());
    }

    private static JsonNode sendJson(int port, String method, String path, String token, String body, int expectedStatus) throws Exception {
        HttpResponse<byte[]> response = sendRaw(port, method, path, token, body);
        assertEquals(expectedStatus, response.statusCode(), method + " " + path + " -> " + new String(response.body(), StandardCharsets.UTF_8));
        return JSON.readTree(response.body());
    }

    private static JsonNode getJsonTree(int port, String path) throws Exception {
        HttpResponse<byte[]> response = sendRaw(port, "GET", path, null, null);
        assertEquals(200, response.statusCode(), "GET " + path);
        return JSON.readTree(response.body());
    }

    private static HttpResponse<byte[]> upload(int port, String token, String filename, byte[] bytes) throws Exception {
        String boundary = "----t08bBoundary" + UUID.randomUUID().toString().replace("-", "");
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        out.write(("--" + boundary + "\r\n").getBytes(StandardCharsets.UTF_8));
        out.write(("Content-Disposition: form-data; name=\"file\"; filename=\"" + filename + "\"\r\n").getBytes(StandardCharsets.UTF_8));
        out.write("Content-Type: image/png\r\n\r\n".getBytes(StandardCharsets.UTF_8));
        out.write(bytes);
        out.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        HttpRequest request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1/admin/media"))
                .header("Authorization", "Bearer " + token)
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(out.toByteArray()))
                .build();
        return HTTP.send(request, HttpResponse.BodyHandlers.ofByteArray());
    }

    private static Path createTempStorageDir() {
        try {
            return Files.createTempDirectory("t08b-feature-restart-");
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to create temp media storage dir", ex);
        }
    }
}
