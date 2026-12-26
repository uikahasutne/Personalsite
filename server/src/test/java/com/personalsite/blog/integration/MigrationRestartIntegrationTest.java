package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalsite.blog.BlogServerApplication;
import com.personalsite.blog.support.LocalTestEnvironment;
import org.junit.jupiter.api.Test;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.web.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Boots the application twice against the same isolated database to prove that Flyway does
 * not reapply V1 and the environment bootstrap is idempotent across restarts. The second boot
 * disables documentation endpoints to prove OpenAPI is local-profile only.
 */
class MigrationRestartIntegrationTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final HttpClient HTTP = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5))
            .followRedirects(HttpClient.Redirect.NEVER)
            .build();

    @Test
    void restartsAgainstSameDatabaseWithoutReapplyingMigrationOrRecreatingAdmin() throws Exception {
        Map<String, String> env = LocalTestEnvironment.load();

        try (ConfigurableApplicationContext first = start(env, true)) {
            int port = port(first);
            JdbcTemplate jdbc = first.getBean(JdbcTemplate.class);
            assertDatabaseState(jdbc);
            assertHealth(port);
            String token = loginAndReadUsername(port, env);
            assertMe(port, token, env);
            assertDocs(port, true);
        }

        try (ConfigurableApplicationContext second = start(env, false)) {
            int port = port(second);
            JdbcTemplate jdbc = second.getBean(JdbcTemplate.class);
            assertDatabaseState(jdbc);
            assertHealth(port);
            String token = loginAndReadUsername(port, env);
            assertMe(port, token, env);
            assertDocs(port, false);
        }
    }

    private ConfigurableApplicationContext start(Map<String, String> env, boolean openapiEnabled) {
        List<String> args = new ArrayList<>(List.of(
                "--server.port=0",
                "--app.auth.rate-limit.max-attempts=1000"));
        if (!openapiEnabled) {
            args.add("--app.openapi.enabled=false");
            args.add("--springdoc.api-docs.enabled=false");
            args.add("--springdoc.swagger-ui.enabled=false");
            args.add("--knife4j.enable=false");
        }
        Map<String, Object> properties = new java.util.LinkedHashMap<>(env);
        return new SpringApplicationBuilder(BlogServerApplication.class)
                .web(WebApplicationType.SERVLET)
                .initializers(context -> context.getEnvironment().getPropertySources()
                        .addFirst(new MapPropertySource("localTestEnvironment", properties)))
                .run(args.toArray(String[]::new));
    }

    private static int port(ConfigurableApplicationContext context) {
        return ((ServletWebServerApplicationContext) context).getWebServer().getPort();
    }

    private static void assertDatabaseState(JdbcTemplate jdbc) {
        assertEquals(1, jdbc.queryForObject("SELECT COUNT(*) FROM admin_user WHERE username=?",
                Integer.class, LocalTestEnvironment.required("ADMIN_USERNAME")), "exactly one configured admin");
        assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '1' AND success = 1"),
                "V1 migration recorded exactly once");
        assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '2' AND success = 1"),
                "V2 migration recorded exactly once");
        assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '3' AND success = 1"),
                "V3 media migration recorded exactly once");
        assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '4' AND success = 1"),
                "V4 settings migration recorded exactly once");
        assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM flyway_schema_history WHERE version = '5' AND success = 1"),
                "V5 feature modules migration recorded exactly once");
        assertEquals(13, count(jdbc, "SELECT COUNT(DISTINCT version) FROM flyway_schema_history "
                + "WHERE CAST(version AS UNSIGNED) BETWEEN 1 AND 13 AND success = 1"), "all required migrations");
        assertEquals(0, count(jdbc, "SELECT COUNT(*) FROM (SELECT version FROM flyway_schema_history "
                + "WHERE success = 1 GROUP BY version HAVING COUNT(*) > 1) repeated"), "no repeated migrations");
        assertEquals(0, count(jdbc, "SELECT COUNT(*) FROM flyway_schema_history WHERE success = 0"),
                "no failed migrations");
        for (String table : List.of("admin_user", "article", "category", "tag", "article_tag", "media",
                "site_setting", "media_cleanup_task", "moment", "music", "game", "album", "album_photo",
                "project", "profile", "article_revision")) {
            assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM information_schema.tables "
                            + "WHERE table_schema = DATABASE() AND table_name = '" + table + "'"),
                    "table exists: " + table);
        }
        assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM information_schema.tables "
                        + "WHERE table_schema = DATABASE() AND table_name = 'article' "
                        + "AND table_type = 'BASE TABLE'"),
                "article table is inspectable");
        assertEquals(1, count(jdbc, "SELECT COUNT(DISTINCT index_name) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = 'article' "
                        + "AND index_name = 'ft_article_search' AND index_type = 'FULLTEXT'"),
                "article fulltext index exists");
        assertEquals(3, count(jdbc, "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = 'article' "
                        + "AND index_name = 'ft_article_search'"),
                "article fulltext index covers title, excerpt and markdown");
        assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = 'article' "
                        + "AND index_name = 'uk_article_slug' AND non_unique = 0"),
                "article slug is unique");
        assertEquals(3, count(jdbc, "SELECT COUNT(DISTINCT index_name) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = 'article' "
                        + "AND index_name IN ('idx_article_status_published', 'idx_article_updated', "
                        + "'idx_article_category')"),
                "article status/published/updated/category indexes exist");
        assertEquals(2, count(jdbc, "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = 'article_tag' "
                        + "AND index_name = 'idx_article_tag_tag'"),
                "article_tag reverse index covers tag_id and article_id");
        assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = 'article_tag' "
                        + "AND index_name = 'PRIMARY' AND column_name = 'article_id' AND seq_in_index = 1"),
                "article_tag composite primary key starts with article_id");
        assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = 'article_tag' "
                        + "AND index_name = 'PRIMARY' AND column_name = 'tag_id' AND seq_in_index = 2"),
                "article_tag composite primary key ends with tag_id");

        assertEquals(9, count(jdbc, "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = 'media'"),
                "media table has the contract columns including folder");
        assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = 'media' "
                        + "AND column_name = 'storage_key' AND column_type = 'char(32)' AND is_nullable = 'NO'"),
                "media storage_key is CHAR(32) NOT NULL");
        assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = 'media' "
                        + "AND index_name = 'uk_media_storage_key' AND non_unique = 0"),
                "media storage_key is unique");
        assertEquals(2, count(jdbc, "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = 'media' "
                        + "AND index_name = 'idx_media_created'"),
                "media list order index covers created_at and id");
        assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM information_schema.statistics "
                        + "WHERE table_schema = DATABASE() AND table_name = 'media' "
                        + "AND index_name = 'idx_media_original_name' AND column_name = 'original_name'"),
                "media original_name filter index exists");
        assertEquals(4, count(jdbc, "SELECT COUNT(*) FROM information_schema.table_constraints "
                        + "WHERE table_schema = DATABASE() AND table_name = 'media' AND constraint_type = 'CHECK'"),
                "media size/dimension/key/mime check constraints exist");

        assertEquals(22, count(jdbc, "SELECT COUNT(*) FROM information_schema.columns "
                        + "WHERE table_schema = DATABASE() AND table_name = 'site_setting'"),
                "site_setting table has the contract columns");
        assertEquals(1, count(jdbc, "SELECT COUNT(*) FROM site_setting"),
                "site_setting has exactly one seeded row");
    }

    private static int count(JdbcTemplate jdbc, String sql) {
        Integer value = jdbc.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }

    private static void assertHealth(int port) throws Exception {
        HttpResponse<String> response = send(HttpRequest.newBuilder(uri(port, "/api/v1/health")).GET().build(), port);
        assertEquals(200, response.statusCode(), "health status");
        JsonNode body = JSON.readTree(response.body());
        assertEquals("UP", body.path("status").asText(), "health status field");
        String requestId = response.headers().firstValue("X-Request-Id").orElse(null);
        assertNotNull(requestId, "X-Request-Id header");
        assertFalse(requestId.isBlank(), "X-Request-Id non-blank");
        assertTrue(requestId.equals(body.path("requestId").asText()) || !body.has("requestId"),
                "health response has no mismatched requestId");
    }

    private static String loginAndReadUsername(int port, Map<String, String> env) throws Exception {
        String payload = JSON.writeValueAsString(Map.of(
                "username", env.get("ADMIN_USERNAME"),
                "password", env.get("ADMIN_PASSWORD")));
        HttpRequest request = HttpRequest.newBuilder(uri(port, "/api/v1/admin/auth/login"))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                .build();
        HttpResponse<String> response = send(request, port);
        assertEquals(200, response.statusCode(), "login status");
        JsonNode body = JSON.readTree(response.body());
        assertEquals(3, body.size(), "login field count");
        String token = body.path("accessToken").asText();
        assertFalse(token.isBlank(), "login token present");
        assertEquals(env.get("ADMIN_USERNAME"), body.path("username").asText(), "login username");
        return token;
    }

    private static void assertMe(int port, String token, Map<String, String> env) throws Exception {
        HttpRequest request = HttpRequest.newBuilder(uri(port, "/api/v1/admin/auth/me"))
                .header("Authorization", "Bearer " + token)
                .GET()
                .build();
        HttpResponse<String> response = send(request, port);
        assertEquals(200, response.statusCode(), "me status");
        JsonNode body = JSON.readTree(response.body());
        assertEquals(env.get("ADMIN_USERNAME"), body.path("username").asText(), "me username");
        assertEquals("ADMIN", body.path("role").asText(), "me role");
    }

    private static void assertDocs(int port, boolean expectedEnabled) throws Exception {
        HttpResponse<String> apiDocs = send(
                HttpRequest.newBuilder(uri(port, "/v3/api-docs")).GET().build(), port);
        HttpResponse<String> docHtml = send(
                HttpRequest.newBuilder(uri(port, "/doc.html")).GET().build(), port);
        if (expectedEnabled) {
            assertEquals(200, apiDocs.statusCode(), "api-docs enabled in local profile");
            JsonNode body = JSON.readTree(apiDocs.body());
            assertTrue(body.path("paths").has("/api/v1/health"), "health documented");
            assertTrue(body.path("components").path("securitySchemes").has("bearerAuth"), "bearer scheme documented");
            assertEquals(200, docHtml.statusCode(), "knife4j doc.html enabled in local profile");
        } else {
            assertEquals(404, apiDocs.statusCode(), "api-docs disabled when not local");
            assertEquals("NOT_FOUND", JSON.readTree(apiDocs.body()).path("code").asText(), "unified 404 code");
            assertEquals(404, docHtml.statusCode(), "doc.html disabled when not local");
        }
    }

    private static HttpResponse<String> send(HttpRequest request, int port) throws Exception {
        assertEquals("127.0.0.1", request.uri().getHost(), "requests stay on loopback");
        return HTTP.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
    }

    private static URI uri(int port, String path) {
        return URI.create("http://127.0.0.1:" + port + path);
    }
}
