package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.media.storage.StorageService;
import com.personalsite.blog.support.LocalTestEnvironment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Shared real-HTTP + real-MySQL support for media tests. Every test uses unique original
 * names/slugs and removes only its own rows and storage objects. The storage root is a
 * temporary directory injected per test class.
 */
abstract class MediaIntegrationSupport {

    protected static final String ADMIN_MEDIA = "/api/v1/admin/media";
    protected static final String PUBLIC_MEDIA = "/api/v1/media";
    protected static final String ADMIN_ARTICLES = "/api/v1/admin/articles";
    protected static final String URL_PREFIX = "/api/v1/media/";

    @Autowired
    protected TestRestTemplate rest;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    @Autowired
    protected StorageService storageService;

    protected String runToken;
    protected String namePrefix;
    protected String slugPrefix;
    protected String termPrefix;
    protected String adminToken;

    @BeforeEach
    void setUpMediaTestContext() {
        runToken = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        namePrefix = "t07m-" + runToken + "-";
        slugPrefix = "t07m-" + runToken;
        termPrefix = "T07M-" + runToken;
        adminToken = loginAdmin();
    }

    @AfterEach
    void cleanupOwnMediaTestRows() {
        jdbcTemplate.update("DELETE at FROM article_tag at JOIN article a ON a.id = at.article_id "
                + "WHERE a.slug LIKE ?", slugPrefix + "%");
        jdbcTemplate.update("DELETE FROM article WHERE slug LIKE ?", slugPrefix + "%");
        jdbcTemplate.update("DELETE FROM tag WHERE name LIKE ?", termPrefix + "%");
        jdbcTemplate.update("DELETE FROM category WHERE name LIKE ?", termPrefix + "%");
        List<String> keys = new ArrayList<>(jdbcTemplate.queryForList(
                "SELECT storage_key FROM media WHERE original_name LIKE ?", String.class, namePrefix + "%"));
        jdbcTemplate.update("DELETE FROM media WHERE original_name LIKE ?", namePrefix + "%");
        for (String key : keys) {
            try {
                storageService.delete(key);
            } catch (RuntimeException ignored) {
                // Temporary directory is removed after the class; never fail cleanup on an extra file.
            }
        }
    }

    protected String uniqueName(String suffix) {
        return namePrefix + suffix;
    }

    protected String slug(String suffix) {
        return slugPrefix + "-" + suffix;
    }

    protected String term(String suffix) {
        return termPrefix + "-" + suffix;
    }

    protected String loginAdmin() {
        Map<String, Object> body = Map.of(
                "username", LocalTestEnvironment.required("ADMIN_USERNAME"),
                "password", LocalTestEnvironment.required("ADMIN_PASSWORD"));
        ResponseEntity<JsonNode> response = postJson("/api/v1/admin/auth/login", body, null);
        assertEquals(200, response.getStatusCode().value(), "admin login for media tests");
        String token = response.getBody() == null ? "" : response.getBody().path("accessToken").asText();
        assertFalse(token.isBlank(), "admin token present");
        return token;
    }

    protected String rootUri() {
        String root = rest.getRootUri();
        while (root.endsWith("/")) {
            root = root.substring(0, root.length() - 1);
        }
        return root;
    }

    protected ResponseEntity<JsonNode> getJson(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return rest.exchange(URI.create(rootUri() + path), HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
    }

    protected ResponseEntity<JsonNode> getJsonWithLanguage(String path, String token, String language) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        if (language != null) {
            headers.set(HttpHeaders.ACCEPT_LANGUAGE, language);
        }
        return rest.exchange(URI.create(rootUri() + path), HttpMethod.GET, new HttpEntity<>(headers), JsonNode.class);
    }

    protected ResponseEntity<JsonNode> postJson(String path, Object body, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return rest.exchange(URI.create(rootUri() + path), HttpMethod.POST, new HttpEntity<>(body, headers), JsonNode.class);
    }

    protected ResponseEntity<JsonNode> putJson(String path, Object body, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return rest.exchange(URI.create(rootUri() + path), HttpMethod.PUT, new HttpEntity<>(body, headers), JsonNode.class);
    }

    protected ResponseEntity<JsonNode> deleteJson(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return rest.exchange(URI.create(rootUri() + path), HttpMethod.DELETE, new HttpEntity<>(headers), JsonNode.class);
    }

    protected HttpEntity<ByteArrayResource> filePart(String filename, String contentType, byte[] bytes) {
        ByteArrayResource resource = new ByteArrayResource(bytes) {
            @Override
            public String getFilename() {
                return filename;
            }
        };
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(contentType));
        return new HttpEntity<>(resource, headers);
    }

    protected ResponseEntity<JsonNode> uploadMultipart(MultiValueMap<String, Object> parts, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return rest.exchange(URI.create(rootUri() + ADMIN_MEDIA), HttpMethod.POST,
                new HttpEntity<>(parts, headers), JsonNode.class);
    }

    protected ResponseEntity<JsonNode> upload(String filename, String contentType, byte[] bytes, String token) {
        MultiValueMap<String, Object> parts = new LinkedMultiValueMap<>();
        parts.add("file", filePart(filename, contentType, bytes));
        return uploadMultipart(parts, token);
    }

    protected ResponseEntity<JsonNode> uploadPng(String filename, int width, int height) {
        return upload(filename, "image/png",
                com.personalsite.blog.support.MediaFixtures.png(width, height, java.awt.Color.BLUE), adminToken);
    }

    protected ResponseEntity<byte[]> getMediaBytes(String path) {
        return rest.exchange(URI.create(rootUri() + path), HttpMethod.GET,
                new HttpEntity<>(new HttpHeaders()), byte[].class);
    }

    protected ResponseEntity<JsonNode> postRaw(String path, String body, MediaType mediaType, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(mediaType);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return rest.exchange(URI.create(rootUri() + path), HttpMethod.POST, new HttpEntity<>(body, headers), JsonNode.class);
    }

    protected long countOwnMediaRows() {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM media WHERE original_name LIKE ?", Long.class, namePrefix + "%");
        return count == null ? 0 : count;
    }

    protected String keyFromUrl(String url) {
        assertNotNull(url, "media url present");
        assertTrue(url.startsWith(URL_PREFIX), "media url fixed prefix");
        return url.substring(URL_PREFIX.length());
    }

    protected void assertError(ResponseEntity<JsonNode> response, int expectedStatus, String expectedCode) {
        assertEquals(expectedStatus, response.getStatusCode().value(), "error status");
        JsonNode body = response.getBody();
        assertNotNull(body, "error body");
        assertEquals(3, body.size(), "error field count");
        assertEquals(expectedCode, body.path("code").asText(), "error code");
        assertFalse(body.path("message").asText().isBlank(), "error message present");
        String requestId = response.getHeaders().getFirst("X-Request-Id");
        assertNotNull(requestId, "X-Request-Id header");
        assertFalse(requestId.isBlank(), "X-Request-Id non-blank");
        assertEquals(requestId, body.path("requestId").asText(), "requestId matches header");
        assertNull(response.getHeaders().getFirst("Access-Control-Allow-Origin"), "no CORS header");
        assertNull(response.getHeaders().getFirst("Set-Cookie"), "no cookie");
        assertTrue(MediaType.APPLICATION_JSON.isCompatibleWith(response.getHeaders().getContentType()),
                "error response is JSON");
    }

    protected static Set<String> fieldNames(JsonNode node) {
        Set<String> names = new LinkedHashSet<>();
        Iterator<String> iterator = node.fieldNames();
        while (iterator.hasNext()) {
            names.add(iterator.next());
        }
        return names;
    }

    protected static void assertMediaShape(JsonNode media) {
        assertEquals(new LinkedHashSet<>(List.of(
                        "id", "originalName", "mimeType", "sizeBytes", "width", "height", "url", "createdAt", "folder")),
                fieldNames(media), "Media field names");
        assertTrue(media.path("id").isTextual() && media.path("id").asText().matches("\\d+"),
                "id is a decimal string");
        assertTrue(media.path("mimeType").asText().matches("image/(png|jpeg)"), "detected mime type");
        assertTrue(media.path("sizeBytes").isNumber() && media.path("sizeBytes").asLong() > 0,
                "sizeBytes is a positive number");
        assertTrue(media.path("width").isNumber() && media.path("width").asInt() > 0, "width number");
        assertTrue(media.path("height").isNumber() && media.path("height").asInt() > 0, "height number");
        assertTrue(media.path("url").asText().matches("^/api/v1/media/[0-9a-f]{32}$"),
                "url is fixed /api/v1/media/{key} with lowercase 32 hex key");
        assertTrue(media.path("createdAt").isTextual(), "createdAt is ISO-8601 string");
        Instant.parse(media.path("createdAt").asText());
    }

    protected static void assertPageShape(JsonNode page, int expectedPage, int expectedSize, long expectedTotal) {
        assertEquals(Set.of("items", "page", "size", "total"), fieldNames(page), "page field names");
        assertEquals(expectedPage, page.path("page").asInt(), "page number");
        assertEquals(expectedSize, page.path("size").asInt(), "page size");
        assertEquals(expectedTotal, page.path("total").asLong(), "page total");
        assertTrue(page.path("items").isArray(), "items array");
    }

    protected Map<String, Object> articlePayload(String slug, String title, String markdown, String excerpt,
                                                 String categoryName, List<String> tagNames, String status) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("slug", slug);
        body.put("markdown", markdown);
        body.put("excerpt", excerpt);
        body.put("categoryName", categoryName);
        body.put("tagNames", tagNames);
        body.put("status", status);
        return body;
    }

    protected JsonNode createArticleOk(String slug, String title, String markdown, String excerpt,
                                       String categoryName, List<String> tagNames, String status) {
        ResponseEntity<JsonNode> response = postJson(ADMIN_ARTICLES,
                articlePayload(slug, title, markdown, excerpt, categoryName, tagNames, status), adminToken);
        assertEquals(201, response.getStatusCode().value(), "create article status");
        assertNotNull(response.getBody(), "create article body");
        return response.getBody();
    }

    protected JsonNode updateArticleOk(String id, String slug, String title, String markdown, String excerpt,
                                       String categoryName, List<String> tagNames, String status) {
        ResponseEntity<JsonNode> response = putJson(ADMIN_ARTICLES + "/" + id,
                articlePayload(slug, title, markdown, excerpt, categoryName, tagNames, status), adminToken);
        assertEquals(200, response.getStatusCode().value(), "update article status");
        assertNotNull(response.getBody(), "update article body");
        return response.getBody();
    }

    protected static String query(String value) {
        return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
    }
}
