package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.support.LocalTestEnvironment;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Instant;
import java.time.LocalDateTime;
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
 * Shared real-HTTP + real-MySQL test helpers. Every test method uses a unique slug/term prefix
 * and removes only its own rows afterwards, so runs are repeatable and never touch existing data.
 * Row cleanup (rather than test-level rollback) is required because InnoDB FULLTEXT indexes are
 * only searchable after commit in a separate request transaction.
 */
abstract class ArticleIntegrationSupport {

    protected static final String ARTICLES = "/api/v1/articles";
    protected static final String ADMIN_ARTICLES = "/api/v1/admin/articles";

    @Autowired
    protected TestRestTemplate rest;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    protected String runToken;
    protected String slugPrefix;
    protected String termPrefix;
    protected String adminToken;

    @BeforeEach
    void setUpArticleTestContext() {
        runToken = UUID.randomUUID().toString().replace("-", "").substring(0, 10);
        slugPrefix = "t04-" + runToken;
        termPrefix = "T04-" + runToken;
        adminToken = loginAdmin();
    }

    @AfterEach
    void cleanupOwnRows() {
        jdbcTemplate.update("DELETE FROM article_revision WHERE snapshot->>'$.slug' LIKE ?", slugPrefix + "%");
        jdbcTemplate.update("DELETE at FROM article_tag at JOIN article a ON a.id = at.article_id "
                + "WHERE a.slug LIKE ?", slugPrefix + "%");
        jdbcTemplate.update("DELETE FROM article WHERE slug LIKE ?", slugPrefix + "%");
        jdbcTemplate.update("DELETE FROM tag WHERE name LIKE ?", termPrefix + "%");
        jdbcTemplate.update("DELETE FROM category WHERE name LIKE ?", termPrefix + "%");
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
        ResponseEntity<JsonNode> response = post("/api/v1/admin/auth/login", body, null);
        assertEquals(200, response.getStatusCode().value(), "admin login for article tests");
        String token = response.getBody() == null ? "" : response.getBody().path("accessToken").asText();
        assertFalse(token.isBlank(), "admin token present");
        return token;
    }

    protected Map<String, Object> payload(String slug, String title, String markdown, String excerpt,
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
        ResponseEntity<JsonNode> response = post(ADMIN_ARTICLES,
                payload(slug, title, markdown, excerpt, categoryName, tagNames, status), adminToken);
        assertEquals(201, response.getStatusCode().value(), "create article status");
        JsonNode body = response.getBody();
        assertNotNull(body, "create article body");
        return body;
    }

    protected JsonNode createDraftOk(String slug, String title, String markdown) {
        return createArticleOk(slug, title, markdown, null, null, null, "DRAFT");
    }

    protected JsonNode createPublishedOk(String slug, String title, String markdown) {
        return createArticleOk(slug, title, markdown, null, null, null, "PUBLISHED");
    }

    protected JsonNode updateArticleOk(String id, String slug, String title, String markdown, String excerpt,
                                       String categoryName, List<String> tagNames, String status) {
        ResponseEntity<JsonNode> response = put(ADMIN_ARTICLES + "/" + id,
                payload(slug, title, markdown, excerpt, categoryName, tagNames, status), adminToken);
        assertEquals(200, response.getStatusCode().value(), "update article status");
        assertNotNull(response.getBody(), "update article body");
        return response.getBody();
    }

    protected ResponseEntity<JsonNode> get(String path) {
        return get(path, null);
    }

    protected ResponseEntity<JsonNode> get(String path, String token) {
        HttpHeaders headers = new HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return exchange(path, HttpMethod.GET, new HttpEntity<>(headers));
    }

    protected ResponseEntity<JsonNode> post(String path, Object body) {
        return post(path, body, null);
    }

    protected ResponseEntity<JsonNode> post(String path, Object body, String token) {
        HttpHeaders headers = jsonHeaders(token);
        return exchange(path, HttpMethod.POST, new HttpEntity<>(body, headers));
    }

    protected ResponseEntity<JsonNode> postNoBody(String path) {
        HttpHeaders headers = new HttpHeaders();
        return exchange(path, HttpMethod.POST, new HttpEntity<>(headers));
    }

    protected ResponseEntity<JsonNode> put(String path, Object body, String token) {
        HttpHeaders headers = jsonHeaders(token);
        return exchange(path, HttpMethod.PUT, new HttpEntity<>(body, headers));
    }

    protected ResponseEntity<JsonNode> postRawJson(String path, String rawJson, String token) {
        HttpHeaders headers = jsonHeaders(token);
        return exchange(path, HttpMethod.POST, new HttpEntity<>(rawJson, headers));
    }

    protected ResponseEntity<JsonNode> getWithAcceptLanguage(String path, String acceptLanguage) {
        HttpHeaders headers = new HttpHeaders();
        headers.set(HttpHeaders.ACCEPT_LANGUAGE, acceptLanguage);
        return exchange(path, HttpMethod.GET, new HttpEntity<>(headers));
    }

    protected ResponseEntity<JsonNode> postWithAcceptLanguage(String path, Object body, String token,
                                                              String acceptLanguage) {
        HttpHeaders headers = jsonHeaders(token);
        headers.set(HttpHeaders.ACCEPT_LANGUAGE, acceptLanguage);
        return exchange(path, HttpMethod.POST, new HttpEntity<>(body, headers));
    }

    protected ResponseEntity<JsonNode> postRawContentType(String path, String body, MediaType mediaType,
                                                          String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(mediaType);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return exchange(path, HttpMethod.POST, new HttpEntity<>(body, headers));
    }

    /**
     * Resolves the path against the random test port and passes a pre-built URI so already
     * URL-encoded query strings (for example Chinese q values) are not double encoded.
     */
    private ResponseEntity<JsonNode> exchange(String path, HttpMethod method, HttpEntity<?> entity) {
        String root = rest.getRootUri();
        while (root.endsWith("/")) {
            root = root.substring(0, root.length() - 1);
        }
        java.net.URI uri = java.net.URI.create(root + path);
        return rest.exchange(uri, method, entity, JsonNode.class);
    }

    protected static String query(String value) {
        return java.net.URLEncoder.encode(value, java.nio.charset.StandardCharsets.UTF_8);
    }

    protected static void assertPageShape(JsonNode page, int expectedPage, int expectedSize, long expectedTotal) {
        assertEquals(Set.of("items", "page", "size", "total"), fieldNames(page), "page field names");
        assertEquals(expectedPage, page.path("page").asInt(), "page number");
        assertEquals(expectedSize, page.path("size").asInt(), "page size");
        assertEquals(expectedTotal, page.path("total").asLong(), "page total");
        assertTrue(page.path("items").isArray(), "items array");
    }

    private static HttpHeaders jsonHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return headers;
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
    }

    protected static Set<String> fieldNames(JsonNode node) {
        Set<String> names = new LinkedHashSet<>();
        Iterator<String> iterator = node.fieldNames();
        while (iterator.hasNext()) {
            names.add(iterator.next());
        }
        return names;
    }

    protected static void assertSummaryShape(JsonNode summary) {
        assertEquals(new LinkedHashSet<>(List.of(
                        "id", "slug", "title", "contentType", "coverUrl", "excerpt", "category", "tags",
                        "publishedAt", "updatedAt", "viewCount")),
                fieldNames(summary), "Summary field names");
        assertTrue(summary.path("id").isTextual() && summary.path("id").asText().matches("\\d+"),
                "id is a decimal string");
        assertTrue(summary.path("viewCount").isNumber(), "viewCount is a number");
        assertTrue(summary.path("tags").isArray(), "tags is an array");
        assertTrue(summary.path("category").isObject() || summary.path("category").isNull(),
                "category is Term or null");
        if (summary.path("category").isObject()) {
            assertEquals(Set.of("id", "name"), fieldNames(summary.path("category")), "Term fields");
            assertTrue(summary.path("category").path("id").isTextual(), "Term id is string");
        }
        for (JsonNode tag : summary.path("tags")) {
            assertEquals(Set.of("id", "name"), fieldNames(tag), "Term fields");
            assertTrue(tag.path("id").isTextual(), "Tag id is string");
        }
        assertTrue(summary.path("updatedAt").isTextual(), "updatedAt is ISO string");
        Instant.parse(summary.path("updatedAt").asText());
        if (!summary.path("publishedAt").isNull()) {
            assertTrue(summary.path("publishedAt").isTextual(), "publishedAt is ISO string or null");
            Instant.parse(summary.path("publishedAt").asText());
        }
    }

    protected static void assertDetailShape(JsonNode detail) {
        assertEquals(new LinkedHashSet<>(List.of(
                        "id", "slug", "title", "contentType", "coverUrl", "excerpt", "category", "tags", "publishedAt",
                        "updatedAt", "viewCount", "markdown", "previous", "next", "related")),
                fieldNames(detail), "Detail field names");
        assertTrue(detail.path("markdown").isTextual(), "markdown present");
        assertTrue(detail.path("previous").isNull() || detail.path("previous").isObject(), "previous link or null");
        assertTrue(detail.path("next").isNull() || detail.path("next").isObject(), "next link or null");
        assertTrue(detail.path("related").isArray(), "related array");
        assertTrue(detail.path("related").size() <= 4, "related at most four");
        for (JsonNode related : detail.path("related")) {
            assertSummaryShape(related);
        }
    }

    protected static void assertAdminSummaryShape(JsonNode summary) {
        assertEquals(new LinkedHashSet<>(List.of(
                        "id", "slug", "title", "contentType", "coverUrl", "excerpt", "category", "tags", "publishedAt",
                        "updatedAt", "viewCount", "status")),
                fieldNames(summary), "AdminSummary field names");
        assertTrue(summary.path("status").isTextual(), "status text");
    }

    protected static void assertAdminDetailShape(JsonNode detail) {
        assertEquals(new LinkedHashSet<>(List.of(
                        "id", "slug", "title", "contentType", "coverUrl", "excerpt", "category", "tags", "publishedAt",
                        "updatedAt", "viewCount", "markdown", "status")),
                fieldNames(detail), "AdminDetail field names");
        assertTrue(detail.path("markdown").isTextual(), "markdown text");
        assertTrue(detail.path("status").isTextual(), "status text");
    }

    protected static List<String> slugs(JsonNode page) {
        List<String> result = new ArrayList<>();
        for (JsonNode item : page.path("items")) {
            result.add(item.path("slug").asText());
        }
        return result;
    }

    protected void setPublishedAt(String slug, LocalDateTime publishedAtUtc) {
        int updated = jdbcTemplate.update(
                "UPDATE article SET published_at = ? WHERE slug = ?", publishedAtUtc, slug);
        assertEquals(1, updated, "published_at updated for test fixture");
    }

    protected long countArticleRows(String slugPattern) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM article WHERE slug LIKE ?", Long.class, slugPattern);
        return count == null ? 0 : count;
    }
}
