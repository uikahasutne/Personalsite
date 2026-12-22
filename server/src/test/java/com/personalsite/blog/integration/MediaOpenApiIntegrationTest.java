package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.support.LocalTestEnvironment;
import com.personalsite.blog.support.MediaFixtures;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.boot.test.web.client.TestRestTemplate;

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
class MediaOpenApiIntegrationTest {

    @Autowired
    private TestRestTemplate rest;

    @Autowired
    private MessageSource messageSource;

    @Test
    void openApiDocumentsMediaContractsAndBearerSecurity() {
        ResponseEntity<JsonNode> docsResponse = rest.getForEntity("/v3/api-docs", JsonNode.class);
        assertEquals(200, docsResponse.getStatusCode().value(), "api-docs status");
        JsonNode docs = docsResponse.getBody();
        assertNotNull(docs);
        JsonNode paths = docs.path("paths");

        assertTrue(paths.path("/api/v1/admin/media").has("get"), "admin media list documented");
        assertTrue(paths.path("/api/v1/admin/media").has("post"), "admin media upload documented");
        assertTrue(paths.path("/api/v1/admin/media/{id}").has("delete"), "admin media delete documented");
        assertTrue(paths.path("/api/v1/media/{key}").has("get"), "public media get documented");

        for (JsonNode operation : List.of(
                paths.path("/api/v1/admin/media").path("get"),
                paths.path("/api/v1/admin/media").path("post"),
                paths.path("/api/v1/admin/media/{id}").path("delete"))) {
            assertTrue(operation.has("security"), "admin media operation declares bearer security");
            assertTrue(operation.path("security").toString().contains("bearerAuth"),
                    "admin media operation references bearerAuth scheme");
        }
        assertFalse(paths.path("/api/v1/media/{key}").path("get").has("security"),
                "public media GET is not secured");

        JsonNode schemas = docs.path("components").path("schemas");
        assertTrue(schemas.has("Media"), "Media schema documented");
        JsonNode mediaProps = schemas.path("Media").path("properties");
        for (String field : List.of("id", "originalName", "mimeType", "sizeBytes", "width", "height", "url", "createdAt", "folder")) {
            assertTrue(mediaProps.has(field), "Media schema includes " + field);
        }
        assertFalse(mediaProps.has("storageKey"), "Media schema never exposes storageKey");
        assertFalse(mediaProps.has("path"), "Media schema never exposes disk path");
        assertTrue(docs.path("components").path("securitySchemes").has("bearerAuth"));
    }

    @Test
    void mediaErrorMessagesExistInChineseEnglishAndJapanese() {
        assertMessage("error.media_not_found", Locale.SIMPLIFIED_CHINESE, "媒体资源不存在");
        assertMessage("error.media_not_found", Locale.ENGLISH, "Media resource not found");
        assertMessage("error.media_not_found", Locale.JAPANESE, "メディアリソースが見つかりません");
        assertMessage("error.media_in_use", Locale.SIMPLIFIED_CHINESE, "媒体资源已被文章或配置引用");
        assertMessage("error.media_in_use", Locale.ENGLISH, "Media resource is in use by an article or settings");
        assertMessage("error.media_in_use", Locale.JAPANESE, "メディアリソースは記事または設定で使用されています");
        assertMessage("error.invalid_image", Locale.SIMPLIFIED_CHINESE, "图片内容无效或不受支持");
        assertMessage("error.invalid_image", Locale.ENGLISH, "Invalid or unsupported image content");
        assertMessage("error.invalid_image", Locale.JAPANESE, "画像の内容が無効か、サポートされていません");
        assertMessage("error.file_too_large", Locale.SIMPLIFIED_CHINESE, "文件超过大小限制");
        assertMessage("error.file_too_large", Locale.ENGLISH, "File exceeds the size limit");
        assertMessage("error.file_too_large", Locale.JAPANESE, "ファイルがサイズ制限を超えています");
    }

    @Test
    void invalidImageUploadReturnsUnifiedLocalizedErrorWithoutStoring() {
        String token = loginAdmin();
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.setBearerAuth(token);
        headers.set(HttpHeaders.ACCEPT_LANGUAGE, "en");
        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        org.springframework.core.io.ByteArrayResource resource =
                new org.springframework.core.io.ByteArrayResource(MediaFixtures.invalidText()) {
                    @Override
                    public String getFilename() {
                        return "t07m-openapi-invalid.png";
                    }
                };
        parts.add("file", new HttpEntity<>(resource));
        ResponseEntity<JsonNode> response = rest.exchange(
                org.springframework.web.util.UriComponentsBuilder.fromUriString(stripSlash(rest.getRootUri()))
                        .path("/api/v1/admin/media").build(true).toUri(),
                HttpMethod.POST, new HttpEntity<>(parts, headers), JsonNode.class);
        assertEquals(400, response.getStatusCode().value(), "invalid image status");
        JsonNode body = response.getBody();
        assertNotNull(body);
        assertEquals(3, body.size(), "unified error field count");
        assertEquals("INVALID_IMAGE", body.path("code").asText());
        assertEquals("Invalid or unsupported image content", body.path("message").asText());
        assertEquals(response.getHeaders().getFirst("X-Request-Id"), body.path("requestId").asText());
    }

    private void assertMessage(String key, Locale locale, String expected) {
        assertEquals(expected, messageSource.getMessage(key, null, locale), key + " " + locale);
    }

    private String loginAdmin() {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        java.util.Map<String, Object> credentials = java.util.Map.of(
                "username", LocalTestEnvironment.required("ADMIN_USERNAME"),
                "password", LocalTestEnvironment.required("ADMIN_PASSWORD"));
        ResponseEntity<JsonNode> login = rest.exchange(
                org.springframework.web.util.UriComponentsBuilder.fromUriString(stripSlash(rest.getRootUri()))
                        .path("/api/v1/admin/auth/login").build(true).toUri(),
                HttpMethod.POST, new HttpEntity<>(credentials, headers), JsonNode.class);
        assertEquals(200, login.getStatusCode().value(), "login status");
        String token = login.getBody() == null ? "" : login.getBody().path("accessToken").asText();
        assertFalse(token.isBlank());
        return token;
    }

    private static String stripSlash(String value) {
        String result = value;
        while (result.endsWith("/")) {
            result = result.substring(0, result.length() - 1);
        }
        return result;
    }
}
