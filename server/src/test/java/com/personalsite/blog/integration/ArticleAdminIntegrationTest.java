package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.support.LocalTestEnvironment;
import com.personalsite.blog.support.TestJwtFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.auth.rate-limit.max-attempts=1000",
                "app.auth.rate-limit.window=PT1M"
        })
@ContextConfiguration(initializers = LocalTestEnvironment.Initializer.class)
class ArticleAdminIntegrationTest extends ArticleIntegrationSupport {
    @Test
    void oldVersionsRequireAuthenticationAndRestoreWithoutPublishing() {
        String slug = slug("history");
        String title = term("original");
        var created = createArticleOk(slug, title, "previous", null, null, List.of(), "PUBLISHED");
        updateArticleOk(created.path("id").asText(), slug, "new", "current", null, null, List.of(), "DRAFT");
        String path = "/api/v1/admin/article-revisions";
        assertError(get(path), 401, "UNAUTHORIZED");
        JsonNode row = get(path, adminToken).getBody().get(0);
        assertEquals(title, row.path("title").asText());
        assertFalse(row.has("markdown"));
        String version = path + "/" + row.path("id").asText();
        assertError(get(version), 401, "UNAUTHORIZED");
        var copy = get(version, adminToken).getBody();
        assertEquals("PRIVATE", copy.path("status").asText());
        assertEquals("previous", copy.path("markdown").asText());
        assertError(get(ARTICLES + "/" + slug), 404, "ARTICLE_NOT_FOUND");
    }

    @Test
    void privateArticleIsReadableOnlyByAdminAndDisappearsWhenMadePrivateAgain() {
        String slug = slug("private");
        String category = term("private-category");
        String tag = term("private-tag");
        String markdown = "后台可读 " + runToken;
        JsonNode archiveBaseline = get("/api/v1/archives").getBody();
        JsonNode created = createArticleOk(slug, "私密记录", markdown, null, category, List.of(tag), "PRIVATE");
        String adminPath = ADMIN_ARTICLES + "/" + created.path("id").asText();
        String publicPath = ARTICLES + "/" + slug;

        assertEquals("PRIVATE", created.path("status").asText());
        assertTrue(created.path("publishedAt").isNull());
        assertError(get(adminPath), 401, "UNAUTHORIZED");
        var preview = get(adminPath, adminToken);
        assertEquals(200, preview.getStatusCode().value());
        assertEquals(markdown, preview.getBody().path("markdown").asText());
        assertTrue(preview.getHeaders().getCacheControl().contains("no-store"));
        assertEquals(List.of(slug), slugs(get(ADMIN_ARTICLES + "?status=PRIVATE&q=" + runToken, adminToken).getBody()));
        assertError(get(publicPath, adminToken), 404, "ARTICLE_NOT_FOUND");

        var published = updateArticleOk(created.path("id").asText(), slug, "公开记录", markdown, null,
                category, List.of(tag), "PUBLISHED");
        assertFalse(published.path("publishedAt").isNull());
        assertEquals(200, get(publicPath).getStatusCode().value());
        assertEquals(List.of(slug), slugs(get(ARTICLES + "?q=" + runToken).getBody()));

        var hidden = updateArticleOk(created.path("id").asText(), slug, "私密记录", markdown, null,
                category, List.of(tag), "PRIVATE");
        assertTrue(hidden.path("publishedAt").isNull());
        assertError(get(publicPath), 404, "ARTICLE_NOT_FOUND");
        assertError(postNoBody(publicPath + "/views"), 404, "ARTICLE_NOT_FOUND");
        assertEquals(List.of(), slugs(get(ARTICLES + "?q=" + runToken).getBody()));
        assertFalse(get("/api/v1/categories").getBody().toString().contains(category));
        assertFalse(get("/api/v1/tags").getBody().toString().contains(tag));
        assertEquals(archiveBaseline, get("/api/v1/archives").getBody());
    }

    @Test
    void sectionsSeparateCategoriesAndSupportMovingPublishedContent() {
        String name = "Java" + runToken;
        var article = createArticleOk(slug("post"), "文章", "body", null, name, List.of(name), "PUBLISHED");
        var data = payload(slug("note"), slug("note"), "body", null, name, List.of(name), "PUBLISHED");
        data.put("contentType", "NOTE");
        var note = post(ADMIN_ARTICLES, data, adminToken).getBody();
        assertEquals("NOTE", note.path("contentType").asText());
        org.junit.jupiter.api.Assertions.assertNotEquals(article.path("category"),note.path("category"));
        var detail = get(ARTICLES + "/" + slug("note"), null).getBody();
        assertEquals("NOTE", detail.path("contentType").asText());
        assertEquals(0, detail.path("related").size());
        for (String direction : List.of("previous", "next")) {
            org.junit.jupiter.api.Assertions.assertNotEquals(slug("post"), detail.path(direction).path("slug").asText());
        }
        assertEquals(1, get(ADMIN_ARTICLES + "?contentType=NOTE&q=" + slug("note"), adminToken).getBody().path("total").asInt());
        data.put("contentType", "ARTICLE");
        var moved = put(ADMIN_ARTICLES + "/" + note.path("id").asText(), data, adminToken).getBody();
        assertEquals(article.path("category"), moved.path("category"));
        assertEquals("ARTICLE", moved.path("contentType").asText());
        data.put("contentType", "OTHER");
        assertEquals(400, post(ADMIN_ARTICLES,data,adminToken).getStatusCode().value());
    }


    @Test
    void adminListFiltersByStatusQueryAndOrdersByUpdatedAtThenId() {
        String token = "管理列表" + runToken;
        JsonNode p1 = createArticleOk(slug("p1"), token + "-p1", "body p1", null, null, null, "PUBLISHED");
        JsonNode p2 = createArticleOk(slug("p2"), token + "-p2", "body p2", null, null, null, "DRAFT");
        JsonNode p3 = createArticleOk(slug("p3"), token + "-p3", "body p3", null, null, null, "PUBLISHED");
        String p1Id = p1.path("id").asText();
        String p2Id = p2.path("id").asText();
        String p3Id = p3.path("id").asText();

        jdbcTemplate.update("UPDATE article SET updated_at = ? WHERE id = ?",
                LocalDateTime.of(2099, 4, 1, 0, 0, 10), Long.valueOf(p1Id));
        jdbcTemplate.update("UPDATE article SET updated_at = ? WHERE id = ?",
                LocalDateTime.of(2099, 4, 1, 0, 0, 10), Long.valueOf(p2Id));
        jdbcTemplate.update("UPDATE article SET updated_at = ? WHERE id = ?",
                LocalDateTime.of(2099, 4, 1, 0, 0, 9), Long.valueOf(p3Id));

        JsonNode list = get(ADMIN_ARTICLES + "?q=" + query(token) + "&size=10", adminToken).getBody();
        assertPageShape(list, 1, 10, 3);
        List<String> order = new ArrayList<>();
        for (JsonNode item : list.path("items")) {
            assertAdminSummaryShape(item);
            order.add(item.path("slug").asText());
        }
        assertEquals(List.of(slug("p2"), slug("p1"), slug("p3")), order,
                "updatedAt desc, id desc tie-break");

        JsonNode drafts = get(ADMIN_ARTICLES + "?q=" + query(token) + "&status=DRAFT", adminToken).getBody();
        assertPageShape(drafts, 1, 20, 1);
        assertEquals(slug("p2"), drafts.path("items").get(0).path("slug").asText());
        assertEquals("DRAFT", drafts.path("items").get(0).path("status").asText());
        assertTrue(drafts.path("items").get(0).path("publishedAt").isNull());

        JsonNode published = get(ADMIN_ARTICLES + "?q=" + query(token) + "&status=PUBLISHED", adminToken).getBody();
        assertPageShape(published, 1, 20, 2);
        assertEquals(List.of(slug("p1"), slug("p3")), slugs(published));

        JsonNode page1 = get(ADMIN_ARTICLES + "?q=" + query(token) + "&size=2&page=1", adminToken).getBody();
        JsonNode emptyParams = get(ADMIN_ARTICLES + "?q=" + query(token)
                + "&status=&page=&size=", adminToken).getBody();
        assertPageShape(emptyParams, 1, 20, 3);
        assertPageShape(page1, 1, 2, 3);
        assertEquals(List.of(slug("p2"), slug("p1")), slugs(page1));
        JsonNode page2 = get(ADMIN_ARTICLES + "?q=" + query(token) + "&size=2&page=2", adminToken).getBody();
        assertPageShape(page2, 2, 2, 3);
        assertEquals(List.of(slug("p3")), slugs(page2));

        assertError(get(ADMIN_ARTICLES + "?status=FOO", adminToken), 400, "VALIDATION_ERROR");
        assertError(get(ADMIN_ARTICLES + "?page=0", adminToken), 400, "VALIDATION_ERROR");
        assertError(get(ADMIN_ARTICLES + "?q=" + "x".repeat(101), adminToken), 400, "VALIDATION_ERROR");

        ResponseEntity<JsonNode> detail = get(ADMIN_ARTICLES + "/" + p2Id, adminToken);
        assertEquals(200, detail.getStatusCode().value());
        assertAdminDetailShape(detail.getBody());
        assertEquals("DRAFT", detail.getBody().path("status").asText());
        assertEquals("body p2", detail.getBody().path("markdown").asText());
        assertTrue(detail.getBody().path("publishedAt").isNull());
    }

    @Test
    void duplicateSlugReturns409AndRollsBackNewTermsAndArticleRelations() {
        String c0 = term("原分类");
        String t0 = term("原标签");
        String cb = term("B分类");
        String tb = term("B标签");
        String s1 = slug("slug-a");
        String s2 = slug("slug-b");

        JsonNode a = createArticleOk(s1, "原创文章" + runToken, "original body", "orig excerpt",
                c0, List.of(t0), "PUBLISHED");
        JsonNode b = createArticleOk(s2, "B文章" + runToken, "b body", "b excerpt",
                cb, List.of(tb), "PUBLISHED");
        String aId = a.path("id").asText();
        String bId = b.path("id").asText();
        String aCategoryId = a.path("category").path("id").asText();
        String aTagId = a.path("tags").get(0).path("id").asText();
        String bCategoryId = b.path("category").path("id").asText();
        String bTagId = b.path("tags").get(0).path("id").asText();

        String rollbackCategory = term("回滚分类");
        String rollbackTag = term("回滚标签");
        ResponseEntity<JsonNode> duplicateCreate = post(ADMIN_ARTICLES,
                payload(s1, "重复文章", "duplicate body", null, rollbackCategory,
                        List.of(rollbackTag), "PUBLISHED"), adminToken);
        assertError(duplicateCreate, 409, "SLUG_CONFLICT");
        assertFalse(duplicateCreate.getBody().path("message").asText().isBlank());
        assertEquals(0, countCategoryByName(rollbackCategory), "new category rolled back on slug conflict");
        assertEquals(0, countTagByName(rollbackTag), "new tag rolled back on slug conflict");
        assertEquals(2, countArticleRows(slugPrefix + "%"), "no third article inserted");

        JsonNode aAfter = get(ADMIN_ARTICLES + "/" + aId, adminToken).getBody();
        assertEquals("原创文章" + runToken, aAfter.path("title").asText());
        assertEquals("original body", aAfter.path("markdown").asText());
        assertEquals("orig excerpt", aAfter.path("excerpt").asText());
        assertEquals(aCategoryId, aAfter.path("category").path("id").asText());
        assertEquals(aTagId, aAfter.path("tags").get(0).path("id").asText());

        String updateRollbackCategory = term("回滚更新分类");
        String updateRollbackTag = term("回滚更新标签");
        ResponseEntity<JsonNode> duplicateUpdate = put(ADMIN_ARTICLES + "/" + bId,
                payload(s1, "不应写入", "changed body", "changed excerpt", updateRollbackCategory,
                        List.of(updateRollbackTag), "PUBLISHED"), adminToken);
        assertError(duplicateUpdate, 409, "SLUG_CONFLICT");
        assertEquals(0, countCategoryByName(updateRollbackCategory),
                "new category rolled back on update slug conflict");
        assertEquals(0, countTagByName(updateRollbackTag), "new tag rolled back on update slug conflict");
        assertEquals(2, countArticleRows(slugPrefix + "%"));

        JsonNode bAfter = get(ADMIN_ARTICLES + "/" + bId, adminToken).getBody();
        assertAdminDetailShape(bAfter);
        assertEquals(s2, bAfter.path("slug").asText(), "failed update leaves original slug");
        assertEquals("B文章" + runToken, bAfter.path("title").asText());
        assertEquals("b body", bAfter.path("markdown").asText());
        assertEquals("b excerpt", bAfter.path("excerpt").asText());
        assertEquals(bCategoryId, bAfter.path("category").path("id").asText());
        assertEquals(1, bAfter.path("tags").size());
        assertEquals(bTagId, bAfter.path("tags").get(0).path("id").asText(),
                "failed update keeps original tag relations");
        assertEquals(1, countArticleTagRows(Long.valueOf(bId)), "original relation count intact");
        assertEquals(1, countArticleTagRows(Long.valueOf(aId)));

        // A plain duplicate on update without new terms also returns 409 and leaves A untouched.
        ResponseEntity<JsonNode> duplicateUpdateExisting = put(ADMIN_ARTICLES + "/" + bId,
                payload(s1, "B文章" + runToken, "b body", "b excerpt", cb, List.of(tb), "DRAFT"), adminToken);
        assertError(duplicateUpdateExisting, 409, "SLUG_CONFLICT");
        assertEquals("PUBLISHED", get(ADMIN_ARTICLES + "/" + bId, adminToken).getBody().path("status").asText(),
                "rollback preserves previous status");
    }

    @Test
    void adminArticlePermissionsRequireAdminBearerToken() {
        String username = LocalTestEnvironment.required("ADMIN_USERNAME");
        String secret = LocalTestEnvironment.required("JWT_SECRET");
        Integer version = jdbcTemplate.queryForObject(
                "SELECT token_version FROM admin_user WHERE username = ?", Integer.class, username);
        int currentVersion = version == null ? 0 : version;
        Instant now = Instant.now();
        String userToken = TestJwtFactory.token(username, "USER", currentVersion,
                now, now.plusSeconds(600), "personal-blog", secret);
        String expiredAdminToken = TestJwtFactory.token(username, "ADMIN", currentVersion,
                now.minusSeconds(1800), now.minusSeconds(900), "personal-blog", secret);

        Map<String, Object> validPayload = payload(slug("perm"), "权限测试" + runToken, "body", null,
                null, null, "DRAFT");

        assertError(get(ADMIN_ARTICLES), 401, "UNAUTHORIZED");
        assertError(get(ADMIN_ARTICLES + "/1"), 401, "UNAUTHORIZED");
        assertError(post(ADMIN_ARTICLES, validPayload), 401, "UNAUTHORIZED");
        assertError(put(ADMIN_ARTICLES + "/1", validPayload, null), 401, "UNAUTHORIZED");
        assertError(get(ADMIN_ARTICLES, "not-a-jwt"), 401, "UNAUTHORIZED");
        assertError(get(ADMIN_ARTICLES, expiredAdminToken), 401, "UNAUTHORIZED");

        assertError(get(ADMIN_ARTICLES, userToken), 403, "FORBIDDEN");
        assertError(get(ADMIN_ARTICLES + "/1", userToken), 403, "FORBIDDEN");
        assertError(post(ADMIN_ARTICLES, validPayload, userToken), 403, "FORBIDDEN");
        assertError(put(ADMIN_ARTICLES + "/1", validPayload, userToken), 403, "FORBIDDEN");

        assertEquals(200, get(ADMIN_ARTICLES, adminToken).getStatusCode().value());
        assertEquals(401, post(ADMIN_ARTICLES, validPayload, null).getStatusCode().value());

        for (String publicPath : List.of(ARTICLES, ARTICLES + "?size=1", "/api/v1/categories",
                "/api/v1/tags", "/api/v1/archives")) {
            assertEquals(200, get(publicPath).getStatusCode().value(), "public endpoint " + publicPath);
        }
        assertEquals(0, countArticleRows(slugPrefix + "%"), "forbidden create persisted nothing");
    }

    @Test
    void adminValidationRejectsInvalidInputsWithoutPersisting() {
        String validSlug = slug("valid-echo");
        List<Map<String, Object>> invalidPayloads = new ArrayList<>();
        invalidPayloads.add(payload(validSlug, null, "md", null, null, null, "DRAFT"));
        invalidPayloads.add(payload(validSlug, "   ", "md", null, null, null, "DRAFT"));
        invalidPayloads.add(payload(validSlug, "t".repeat(151), "md", null, null, null, "DRAFT"));
        invalidPayloads.add(payload("Bad_Slug", "title", "md", null, null, null, "DRAFT"));
        invalidPayloads.add(payload("a".repeat(121), "title", "md", null, null, null, "DRAFT"));
        invalidPayloads.add(payload(validSlug, "title", "m".repeat(500_001), null, null, null, "DRAFT"));
        invalidPayloads.add(payload(validSlug, "title", "   ", null, null, null, "PUBLISHED"));
        invalidPayloads.add(payload(validSlug, "title", "md", "e".repeat(301), null, null, "DRAFT"));
        invalidPayloads.add(payload(validSlug, "title", "md", null, "c".repeat(41), null, "DRAFT"));
        invalidPayloads.add(payload(validSlug, "title", "md", null, null, List.of("t".repeat(41)), "DRAFT"));
        List<String> thirteenTags = new ArrayList<>();
        for (int i = 1; i <= 13; i++) {
            thirteenTags.add("tag-" + i);
        }
        invalidPayloads.add(payload(validSlug, "title", "md", null, null, thirteenTags, "DRAFT"));
        invalidPayloads.add(payload(validSlug, "title", "md", null, null, null, "draft"));
        invalidPayloads.add(payload(validSlug, "title", "md", null, null, null, null));

        for (Map<String, Object> invalid : invalidPayloads) {
            assertError(post(ADMIN_ARTICLES, invalid, adminToken), 400, "VALIDATION_ERROR");
        }

        Map<String, Object> invalidWithTerms = payload(validSlug, "", "md", null,
                term("非法分类"), List.of(term("非法标签")), "DRAFT");
        assertError(post(ADMIN_ARTICLES, invalidWithTerms, adminToken), 400, "VALIDATION_ERROR");
        assertEquals(0, countCategoryByName(term("非法分类")));
        assertEquals(0, countTagByName(term("非法标签")));

        assertError(postRawJson(ADMIN_ARTICLES, "{", adminToken), 400, "VALIDATION_ERROR");
        assertError(postRawJson(ADMIN_ARTICLES,
                "{\"title\":1,\"slug\":\"" + slugPrefix + "-type\",\"markdown\":\"m\",\"status\":\"DRAFT\"}",
                adminToken), 400, "VALIDATION_ERROR");
        assertError(postRawJson(ADMIN_ARTICLES,
                "{\"title\":\"t\",\"slug\":\"" + slugPrefix + "-type\",\"markdown\":\"m\","
                        + "\"tagNames\":\"not-array\",\"status\":\"DRAFT\"}",
                adminToken), 400, "VALIDATION_ERROR");
        assertError(postRawContentType(ADMIN_ARTICLES, "{}", MediaType.TEXT_PLAIN, adminToken),
                415, "UNSUPPORTED_MEDIA_TYPE");

        assertEquals(0, countArticleRows(slugPrefix + "%"), "invalid creates persisted nothing");
        assertEquals(0, countCategoryByName(term("非法分类")));
        assertEquals(0, countTagByName(term("非法标签")));
    }

    @Test
    void adminMissingArticleReturns404AndInvalidIdReturns400() {
        Map<String, Object> validPayload = payload(slug("missing"), "不存在" + runToken, "body", null,
                term("不存在分类"), List.of(term("不存在标签")), "PUBLISHED");
        assertError(get(ADMIN_ARTICLES + "/9223372036854775807", adminToken), 404, "ARTICLE_NOT_FOUND");
        assertError(get(ADMIN_ARTICLES + "/not-a-number", adminToken), 400, "VALIDATION_ERROR");
        assertError(put(ADMIN_ARTICLES + "/9223372036854775807", validPayload, adminToken),
                404, "ARTICLE_NOT_FOUND");
        assertError(put(ADMIN_ARTICLES + "/not-a-number", validPayload, adminToken),
                400, "VALIDATION_ERROR");
        assertEquals(0, countCategoryByName(term("不存在分类")),
                "terms are not created when the target article is missing");
        assertEquals(0, countTagByName(term("不存在标签")));
        assertEquals(0, countArticleRows(slugPrefix + "%"));
        assertError(get("/api/v1/articles/" + slug("missing")), 404, "ARTICLE_NOT_FOUND");
    }

    private long countCategoryByName(String name) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM category WHERE name = ?", Long.class, name);
        return count == null ? 0 : count;
    }

    private long countTagByName(String name) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM tag WHERE name = ?", Long.class, name);
        return count == null ? 0 : count;
    }

    private long countArticleTagRows(Long articleId) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM article_tag WHERE article_id = ?", Long.class, articleId);
        return count == null ? 0 : count;
    }
}
