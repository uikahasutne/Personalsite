package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.support.LocalTestEnvironment;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;

import java.util.List;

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
class ArticleOpenApiIntegrationTest extends ArticleIntegrationSupport {

    @Test
    void openApiDocumentsPublicAndAdminArticleContracts() {
        ResponseEntity<JsonNode> docsResponse = get("/v3/api-docs");
        assertEquals(200, docsResponse.getStatusCode().value(), "api-docs status");
        JsonNode docs = docsResponse.getBody();
        assertNotNull(docs);
        JsonNode paths = docs.path("paths");

        assertTrue(paths.path("/api/v1/articles").has("get"), "public list documented");
        assertTrue(paths.path("/api/v1/articles/{slug}").has("get"), "public detail documented");
        assertTrue(paths.path("/api/v1/articles/{slug}/views").has("post"), "view counter documented");
        assertTrue(paths.path("/api/v1/categories").has("get"), "categories documented");
        assertTrue(paths.path("/api/v1/tags").has("get"), "tags documented");
        assertTrue(paths.path("/api/v1/archives").has("get"), "archives documented");
        assertTrue(paths.path("/api/v1/admin/articles").has("get"), "admin list documented");
        assertTrue(paths.path("/api/v1/admin/articles").has("post"), "admin create documented");
        assertTrue(paths.path("/api/v1/admin/articles/{id}").has("get"), "admin detail documented");
        assertTrue(paths.path("/api/v1/admin/articles/{id}").has("put"), "admin update documented");

        for (JsonNode operation : List.of(
                paths.path("/api/v1/admin/articles").path("get"),
                paths.path("/api/v1/admin/articles").path("post"),
                paths.path("/api/v1/admin/articles/{id}").path("get"),
                paths.path("/api/v1/admin/articles/{id}").path("put"))) {
            assertTrue(operation.has("security"), "admin operation declares bearer security");
            assertTrue(operation.path("security").toString().contains("bearerAuth"),
                    "admin operation references bearerAuth scheme");
        }
        assertTrue(docs.path("components").path("securitySchemes").has("bearerAuth"),
                "bearerAuth security scheme documented");

        JsonNode schemas = docs.path("components").path("schemas");
        for (String schemaName : List.of("ArticleSummary", "ArticleDetail", "AdminArticleSummary",
                "AdminArticleDetail", "CountedTerm", "Term", "ArticleLink", "ArchiveEntry",
                "ViewCountResponse", "ArticleEditRequest")) {
            assertTrue(schemas.has(schemaName), "schema documented: " + schemaName);
        }
        assertTrue(schemas.path("ArticleDetail").path("properties").has("related"),
                "detail schema includes related");
        assertTrue(schemas.path("AdminArticleDetail").path("properties").has("markdown"),
                "admin detail schema includes markdown");
        assertTrue(schemas.path("ArticleEditRequest").path("properties").has("tagNames"),
                "edit request schema includes tagNames");

        ResponseEntity<String> docHtml = rest.getForEntity("/doc.html", String.class);
        assertEquals(200, docHtml.getStatusCode().value(), "knife4j doc.html available in local profile");
    }

    @Test
    void newErrorCodesHaveChineseEnglishAndJapaneseMessages() {
        String category = term("国际化分类");
        String tag = term("国际化标签");
        String slug = slug("i18n");
        createArticleOk(slug, "国际化文章" + runToken, "body", null, category, List.of(tag), "PUBLISHED");
        var duplicatePayload = payload(slug, "重复", "body", null, null, null, "DRAFT");

        ResponseEntity<JsonNode> zh = post(ADMIN_ARTICLES, duplicatePayload, adminToken);
        assertError(zh, 409, "SLUG_CONFLICT");
        assertEquals("文章链接标识已存在", zh.getBody().path("message").asText());

        ResponseEntity<JsonNode> en = postWithAcceptLanguage(ADMIN_ARTICLES, duplicatePayload, adminToken, "en");
        assertError(en, 409, "SLUG_CONFLICT");
        assertEquals("Article slug already exists", en.getBody().path("message").asText());

        ResponseEntity<JsonNode> ja = postWithAcceptLanguage(ADMIN_ARTICLES, duplicatePayload, adminToken, "ja");
        assertError(ja, 409, "SLUG_CONFLICT");
        assertEquals("記事のスラッグは既に存在します", ja.getBody().path("message").asText());

        String missingSlug = slug("i18n-missing");
        ResponseEntity<JsonNode> missingZh = get(ARTICLES + "/" + missingSlug);
        assertError(missingZh, 404, "ARTICLE_NOT_FOUND");
        assertEquals("文章不存在", missingZh.getBody().path("message").asText());

        ResponseEntity<JsonNode> missingEn = getWithAcceptLanguage(ARTICLES + "/" + missingSlug, "en");
        assertError(missingEn, 404, "ARTICLE_NOT_FOUND");
        assertEquals("Article not found", missingEn.getBody().path("message").asText());

        ResponseEntity<JsonNode> missingJa = getWithAcceptLanguage(ARTICLES + "/" + missingSlug, "ja");
        assertError(missingJa, 404, "ARTICLE_NOT_FOUND");
        assertEquals("記事が見つかりません", missingJa.getBody().path("message").asText());
        assertFalse(missingEn.getBody().path("requestId").asText().isBlank());
    }
}
