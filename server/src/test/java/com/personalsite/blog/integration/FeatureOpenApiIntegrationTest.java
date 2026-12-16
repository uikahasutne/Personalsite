package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.support.LocalTestEnvironment;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.auth.rate-limit.max-attempts=1000",
                "app.auth.rate-limit.window=PT1M"
        })
@ContextConfiguration(initializers = LocalTestEnvironment.Initializer.class)
class FeatureOpenApiIntegrationTest extends FeatureIntegrationSupport {

    private static final List<String> COLLECTIONS = List.of("moments", "music", "games", "albums", "photos", "projects");

    @Test
    void openApiDocumentsPublicAndAdminFeatureContracts() {
        ResponseEntity<JsonNode> docsResponse = getJson("/v3/api-docs", null);
        assertEquals(200, docsResponse.getStatusCode().value(), "api-docs status");
        JsonNode docs = docsResponse.getBody();
        assertNotNull(docs);
        JsonNode paths = docs.path("paths");
        JsonNode schemas = docs.path("components").path("schemas");

        for (String kind : COLLECTIONS) {
            JsonNode collection = paths.path("/api/v1/" + kind);
            assertTrue(collection.has("get"), "public list documented: " + kind);
            assertTrue(paths.path("/api/v1/" + kind + "/{id}").has("get"), "public detail documented: " + kind);
            JsonNode admin = paths.path("/api/v1/admin/" + kind);
            assertTrue(admin.has("get"), "admin list documented: " + kind);
            assertTrue(admin.has("post"), "admin create documented: " + kind);
            JsonNode adminItem = paths.path("/api/v1/admin/" + kind + "/{id}");
            assertTrue(adminItem.has("get"), "admin detail documented: " + kind);
            assertTrue(adminItem.has("put"), "admin update documented: " + kind);
            assertTrue(adminItem.has("delete"), "admin delete documented: " + kind);
            for (JsonNode operation : List.of(admin.path("get"), admin.path("post"), adminItem.path("get"),
                    adminItem.path("put"), adminItem.path("delete"))) {
                assertTrue(operation.has("security") && operation.path("security").toString().contains("bearerAuth"),
                        "admin operation declares bearerAuth: " + kind);
            }
        }
        JsonNode profile = paths.path("/api/v1/profile");
        assertTrue(profile.has("get"), "public profile documented");
        JsonNode adminProfile = paths.path("/api/v1/admin/profile");
        assertTrue(adminProfile.has("get"), "admin profile get documented");
        assertTrue(adminProfile.has("put"), "admin profile put documented");
        assertTrue(adminProfile.path("get").path("security").toString().contains("bearerAuth"));
        assertTrue(adminProfile.path("put").path("security").toString().contains("bearerAuth"));

        for (String schemaName : List.of("MomentView", "MusicView", "GameView", "AlbumView", "PhotoView",
                "ProjectView", "ProfileView", "SocialLink")) {
            assertTrue(schemas.has(schemaName), "schema documented: " + schemaName);
        }
        assertTrue(schemas.path("PhotoView").path("properties").has("width"), "photo width documented");
        assertTrue(schemas.path("GameView").path("properties").has("playStatus"), "game playStatus documented");
        assertTrue(schemas.path("ProjectView").path("properties").has("techStack"), "project techStack documented");
        assertTrue(schemas.path("MomentView").path("properties").has("publishedAt"), "moment publishedAt documented");
        assertTrue(schemas.path("ProfileView").path("properties").has("intro"), "profile intro documented");
    }

    @Test
    void newErrorCodesHaveChineseEnglishAndJapaneseMessages() {
        ResponseEntity<JsonNode> zh = getJsonWithLanguage(PUBLIC_MOMENTS + "/9223372036854775807", null, "zh");
        assertError(zh, 404, "RESOURCE_NOT_FOUND");
        assertEquals("资源不存在", zh.getBody().path("message").asText());
        ResponseEntity<JsonNode> en = getJsonWithLanguage(PUBLIC_MOMENTS + "/9223372036854775807", null, "en");
        assertError(en, 404, "RESOURCE_NOT_FOUND");
        assertEquals("Resource not found", en.getBody().path("message").asText());
        ResponseEntity<JsonNode> ja = getJsonWithLanguage(PUBLIC_MOMENTS + "/9223372036854775807", null, "ja");
        assertError(ja, 404, "RESOURCE_NOT_FOUND");
        assertEquals("リソースが見つかりません", ja.getBody().path("message").asText());
        assertFalse(ja.getBody().path("requestId").asText().isBlank());

        JsonNode album = createOk(ADMIN_ALBUMS, albumPayload(title("i18n-album"), "", "", 0, false));
        String image = mediaUrl("i18n-photo.png");
        createOk(ADMIN_PHOTOS, photoPayload(album.path("id").asText(), image, "", 0, false));
        ResponseEntity<JsonNode> inUseZh = deleteJson(ADMIN_ALBUMS + "/" + album.path("id").asText(), adminToken);
        assertError(inUseZh, 409, "RESOURCE_IN_USE");
        assertEquals("资源正在被引用，无法删除", inUseZh.getBody().path("message").asText());
        ResponseEntity<JsonNode> inUseEn = deleteWithLanguage(ADMIN_ALBUMS + "/" + album.path("id").asText(), adminToken, "en");
        assertError(inUseEn, 409, "RESOURCE_IN_USE");
        assertEquals("Resource is in use and cannot be deleted", inUseEn.getBody().path("message").asText());
        ResponseEntity<JsonNode> inUseJa = deleteWithLanguage(ADMIN_ALBUMS + "/" + album.path("id").asText(), adminToken, "ja");
        assertError(inUseJa, 409, "RESOURCE_IN_USE");
        assertEquals("リソースは使用中のため削除できません", inUseJa.getBody().path("message").asText());

        // media protection message lists feature references too (uses existing MEDIA_IN_USE code)
        ResponseEntity<JsonNode> mediaInUse = deleteJson(ADMIN_MEDIA + "/" + mediaId(image), adminToken);
        assertError(mediaInUse, 409, "MEDIA_IN_USE");
        assertEquals("媒体资源已被文章或配置引用", mediaInUse.getBody().path("message").asText());
    }

    private String mediaId(String url) {
        return jdbcTemplate.queryForObject("SELECT CAST(id AS CHAR) FROM media WHERE storage_key = ?", String.class, keyFromUrl(url));
    }

    private ResponseEntity<JsonNode> deleteWithLanguage(String path, String token, String language) {
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        if (language != null) {
            headers.set(org.springframework.http.HttpHeaders.ACCEPT_LANGUAGE, language);
        }
        return rest.exchange(java.net.URI.create(rootUri() + path), org.springframework.http.HttpMethod.DELETE,
                new org.springframework.http.HttpEntity<>(headers), JsonNode.class);
    }
}
