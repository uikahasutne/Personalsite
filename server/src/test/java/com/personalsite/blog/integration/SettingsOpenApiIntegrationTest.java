package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.support.LocalTestEnvironment;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.MessageSource;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;

import java.util.List;
import java.util.Locale;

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
class SettingsOpenApiIntegrationTest {

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private MessageSource messageSource;

    @Test
    void openApiDocumentsSettingsContractsAndSecurity() {
        ResponseEntity<JsonNode> docsResponse = rest.getForEntity("/v3/api-docs", JsonNode.class);
        assertEquals(200, docsResponse.getStatusCode().value(), "api-docs status");
        JsonNode docs = docsResponse.getBody();
        assertNotNull(docs);
        JsonNode paths = docs.path("paths");

        assertTrue(paths.path("/api/v1/settings").has("get"), "public settings GET documented");
        assertTrue(paths.path("/api/v1/admin/settings").has("get"), "admin settings GET documented");
        assertTrue(paths.path("/api/v1/admin/settings").has("put"), "admin settings PUT documented");
        assertFalse(paths.path("/api/v1/settings").path("get").has("security"),
                "public settings GET is not secured");
        for (JsonNode operation : List.of(
                paths.path("/api/v1/admin/settings").path("get"),
                paths.path("/api/v1/admin/settings").path("put"))) {
            assertTrue(operation.has("security"), "admin settings operation declares bearer security");
            assertTrue(operation.path("security").toString().contains("bearerAuth"),
                    "admin settings operation references bearerAuth scheme");
        }
        assertTrue(paths.path("/api/v1/admin/settings").path("put").has("requestBody"),
                "settings PUT documents request body");

        JsonNode schemas = docs.path("components").path("schemas");
        for (String schemaName : List.of("SiteSettings", "PlayerSettings", "SeoSettings", "SocialLink")) {
            assertTrue(schemas.has(schemaName), "schema documented: " + schemaName);
        }
        JsonNode properties = schemas.path("SiteSettings").path("properties");
        for (String field : List.of("revision", "name", "logo", "avatar", "signature", "backgrounds",
                "accent", "font", "opacity", "blur", "motion", "particles", "navigation", "modules",
                "socials", "footer", "player", "seo", "announcement")) {
            assertTrue(properties.has(field), "SiteSettings schema includes " + field);
        }
        assertTrue(schemas.path("SiteSettings").path("properties").has("revision"));
        assertTrue(schemas.path("PlayerSettings").path("properties").has("enabled"));
        assertTrue(schemas.path("PlayerSettings").path("properties").has("volume"));
        assertTrue(schemas.path("SeoSettings").path("properties").has("title"));
        assertTrue(schemas.path("SeoSettings").path("properties").has("description"));
        assertTrue(schemas.path("SocialLink").path("properties").has("label"));
        assertTrue(schemas.path("SocialLink").path("properties").has("url"));
    }

    @Test
    void settingsConflictMessagesExistInChineseEnglishAndJapanese() {
        assertEquals("配置已被其他人修改，请刷新后重试",
                messageSource.getMessage("error.settings_conflict", null, Locale.SIMPLIFIED_CHINESE));
        assertEquals("Settings were changed by another request; refresh and try again",
                messageSource.getMessage("error.settings_conflict", null, Locale.ENGLISH));
        assertEquals("設定が他のリクエストで変更されました。更新してから再試行してください",
                messageSource.getMessage("error.settings_conflict", null, Locale.JAPANESE));
    }
}
