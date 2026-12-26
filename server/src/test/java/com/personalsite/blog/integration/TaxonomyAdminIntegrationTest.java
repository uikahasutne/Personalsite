package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.support.LocalTestEnvironment;
import com.personalsite.blog.support.TestJwtFactory;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * T07C backend acceptance for admin category/tag management and draft article deletion against
 * real HTTP + real MySQL. Uses only self-created rows (unique run prefix) and cleans them up.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.auth.rate-limit.max-attempts=1000",
                "app.auth.rate-limit.window=PT1M"
        })
@ContextConfiguration(initializers = LocalTestEnvironment.Initializer.class)
class TaxonomyAdminIntegrationTest extends MediaIntegrationSupport {

    private static final String ADMIN_CATEGORIES = "/api/v1/admin/categories";
    private static final String ADMIN_TAGS = "/api/v1/admin/tags";
    private static final Path STORAGE_DIR = createTempStorageDir();

    @DynamicPropertySource
    static void mediaStorageProperties(DynamicPropertyRegistry registry) {
        registry.add("app.media.storage-dir", STORAGE_DIR::toString);
    }

    private static Path createTempStorageDir() {
        try {
            return Files.createTempDirectory("t07c-taxonomy-it-");
        } catch (IOException ex) {
            throw new IllegalStateException("Unable to create temp media storage dir", ex);
        }
    }

    @AfterAll
    static void removeTempStorageDir() {
        try (var walk = Files.walk(STORAGE_DIR)) {
            walk.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Best-effort cleanup of the class temp directory.
                }
            });
        } catch (IOException ignored) {
            // Best-effort cleanup of the class temp directory.
        }
    }

    private static void assertTermShape(JsonNode term) {
        assertEquals(new LinkedHashSet<>(List.of("id", "name", "articleCount")), fieldNames(term),
                "CountedTerm fields");
        assertTrue(term.path("id").isTextual() && term.path("id").asText().matches("\\d+"),
                "id is a decimal string");
        assertTrue(term.path("name").isTextual(), "name is a string");
        assertTrue(term.path("articleCount").isNumber(), "articleCount is a number");
    }

    private JsonNode createTermOk(String base, String name) {
        ResponseEntity<JsonNode> response = postJson(base, Map.of("name", name), adminToken);
        assertEquals(201, response.getStatusCode().value(), "create term status for " + name);
        assertNotNull(response.getBody(), "create term body");
        assertTermShape(response.getBody());
        assertEquals(0, response.getBody().path("articleCount").asLong(), "new term has zero references");
        return response.getBody();
    }

    private JsonNode findTerm(JsonNode page, String id) {
        for (JsonNode item : page.path("items")) {
            if (id.equals(item.path("id").asText())) {
                return item;
            }
        }
        return null;
    }

    @Test
    void adminListsIncludeZeroReferenceAndDraftCountsWithPagingSearchAndOrdering() {
        String catZero = term("零引用分类");
        String catUsed = term("已用分类");
        String tagZero = term("零引用标签");
        String tagUsed = term("已用标签");

        JsonNode createdCatZero = createTermOk(ADMIN_CATEGORIES, catZero);
        String catZeroId = createdCatZero.path("id").asText();
        assertEquals(catZero, createdCatZero.path("name").asText());
        JsonNode createdCatUsed = createTermOk(ADMIN_CATEGORIES, catUsed);
        String catUsedId = createdCatUsed.path("id").asText();
        JsonNode createdTagZero = createTermOk(ADMIN_TAGS, tagZero);
        String tagZeroId = createdTagZero.path("id").asText();
        JsonNode createdTagUsed = createTermOk(ADMIN_TAGS, tagUsed);
        String tagUsedId = createdTagUsed.path("id").asText();

        // Draft only: admin count includes drafts, public list excludes draft-only terms.
        JsonNode draft = createArticleOk(slug("draft-count"), "草稿计数 " + runToken, "body", null,
                catUsed, List.of(tagUsed), "DRAFT");
        assertEquals(catUsedId, draft.path("category").path("id").asText());
        assertEquals(tagUsedId, draft.path("tags").get(0).path("id").asText());

        JsonNode adminCats = getJson(ADMIN_CATEGORIES + "?q=" + query(termPrefix) + "&size=100",
                adminToken).getBody();
        assertPageShape(adminCats, 1, 100, 2);
        assertNotNull(findTerm(adminCats, catZeroId), "zero-reference category listed");
        assertEquals(0, findTerm(adminCats, catZeroId).path("articleCount").asLong(), "zero references counted");
        assertEquals(1, findTerm(adminCats, catUsedId).path("articleCount").asLong(), "draft counted for category");

        JsonNode adminTags = getJson(ADMIN_TAGS + "?q=" + query(termPrefix) + "&size=100", adminToken).getBody();
        assertPageShape(adminTags, 1, 100, 2);
        assertEquals(0, findTerm(adminTags, tagZeroId).path("articleCount").asLong(), "zero references for tag");
        assertEquals(1, findTerm(adminTags, tagUsedId).path("articleCount").asLong(), "draft counted for tag");

        JsonNode publicCats = getJson("/api/v1/categories", null).getBody();
        assertNotNull(publicCats);
        boolean publicHasUsedDraftTerm = false;
        for (JsonNode item : publicCats) {
            assertNotEquals(catZeroId, item.path("id").asText(), "zero-reference category hidden publicly");
            assertNotEquals(catUsedId, item.path("id").asText(), "draft-only category hidden publicly");
            if (catUsedId.equals(item.path("id").asText())) {
                publicHasUsedDraftTerm = true;
            }
        }
        assertFalse(publicHasUsedDraftTerm, "draft-only term never counted publicly");

        // Publish the draft: admin count becomes 1 and public list exposes articleCount=1.
        updateArticleOk(draft.path("id").asText(), slug("draft-count"), "草稿计数 " + runToken, "body",
                null, catUsed, List.of(tagUsed), "PUBLISHED");
        adminCats = getJson(ADMIN_CATEGORIES + "?q=" + query(termPrefix) + "&size=100", adminToken).getBody();
        assertEquals(1, findTerm(adminCats, catUsedId).path("articleCount").asLong());
        JsonNode publicCatsAfter = getJson("/api/v1/categories", null).getBody();
        JsonNode publicCatEntry = null;
        for (JsonNode item : publicCatsAfter) {
            if (catUsedId.equals(item.path("id").asText())) {
                publicCatEntry = item;
            }
        }
        assertNotNull(publicCatEntry, "published category visible publicly");
        assertEquals(1, publicCatEntry.path("articleCount").asLong(), "public counts published only");
        JsonNode publicTagsAfter = getJson("/api/v1/tags", null).getBody();
        long publicTagCount = -1;
        for (JsonNode item : publicTagsAfter) {
            if (tagUsedId.equals(item.path("id").asText())) {
                publicTagCount = item.path("articleCount").asLong();
            }
        }
        assertEquals(1, publicTagCount, "public tag counts published only");

        // Add a second draft for the same terms: admin counts drafts + published, public still 1.
        createArticleOk(slug("draft-count-2"), "草稿计数二 " + runToken, "body2", null,
                catUsed, List.of(tagUsed), "DRAFT");
        adminCats = getJson(ADMIN_CATEGORIES + "?q=" + query(termPrefix) + "&size=100", adminToken).getBody();
        assertEquals(2, findTerm(adminCats, catUsedId).path("articleCount").asLong());
        adminTags = getJson(ADMIN_TAGS + "?q=" + query(termPrefix) + "&size=100", adminToken).getBody();
        assertEquals(2, findTerm(adminTags, tagUsedId).path("articleCount").asLong(), "two articles reference tag");
        JsonNode publicCatsAfter2 = getJson("/api/v1/categories", null).getBody();
        for (JsonNode item : publicCatsAfter2) {
            if (catUsedId.equals(item.path("id").asText())) {
                assertEquals(1, item.path("articleCount").asLong(), "public counts published only after second draft");
            }
        }

        // Ordering: name ascending. Create names that sort distinctly within prefix.
        String orderA = term("A-排序");
        String orderB = term("B-排序");
        createTermOk(ADMIN_CATEGORIES, orderB);
        createTermOk(ADMIN_CATEGORIES, orderA);
        JsonNode ordered = getJson(ADMIN_CATEGORIES + "?q=" + query(termPrefix + "-") + "&size=100",
                adminToken).getBody();
        List<String> names = new ArrayList<>();
        for (JsonNode item : ordered.path("items")) {
            names.add(item.path("name").asText());
        }
        List<String> sorted = new ArrayList<>(names);
        sorted.sort(String.CASE_INSENSITIVE_ORDER);
        assertEquals(sorted, names, "names sorted ascending");

        // Pagination with size=1 walks all terms including zero-reference ones.
        JsonNode page1 = getJson(ADMIN_CATEGORIES + "?q=" + query(termPrefix) + "&size=1&page=1",
                adminToken).getBody();
        assertPageShape(page1, 1, 1, 4);
        assertEquals(1, page1.path("items").size());
        JsonNode page4 = getJson(ADMIN_CATEGORIES + "?q=" + query(termPrefix) + "&size=1&page=4",
                adminToken).getBody();
        assertPageShape(page4, 4, 1, 4);
        assertEquals(1, page4.path("items").size());
        JsonNode past = getJson(ADMIN_CATEGORIES + "?q=" + query(termPrefix) + "&size=10&page=5",
                adminToken).getBody();
        assertPageShape(past, 5, 10, 4);
        assertEquals(0, past.path("items").size());

        // q is trimmed; reserved LIKE characters are literal; oversized q rejected.
        JsonNode emptyQ = getJson(ADMIN_TAGS + "?q=%20%20&size=100", adminToken).getBody();
        assertTrue(emptyQ.path("total").asLong() >= 2, "blank q lists all");
        JsonNode wildcardQ = getJson(ADMIN_TAGS + "?q=" + query("%_%") + "&size=100", adminToken).getBody();
        assertEquals(0, wildcardQ.path("total").asLong(), "wildcards match literally");
        assertError(getJson(ADMIN_CATEGORIES + "?q=" + "x".repeat(101), adminToken), 400, "VALIDATION_ERROR");
        assertError(getJson(ADMIN_CATEGORIES + "?page=0", adminToken), 400, "VALIDATION_ERROR");
        assertError(getJson(ADMIN_CATEGORIES + "?size=101", adminToken), 400, "VALIDATION_ERROR");
        assertError(getJson(ADMIN_CATEGORIES + "?unknown=1", adminToken), 400, "VALIDATION_ERROR");
        assertError(getJson(ADMIN_CATEGORIES + "?page=1&page=2", adminToken), 400, "VALIDATION_ERROR");
        assertError(getJson(ADMIN_TAGS + "?q=" + query(termPrefix) + "&x=1", adminToken), 400, "VALIDATION_ERROR");
        assertError(getJson(ADMIN_CATEGORIES + "?q=" + "x".repeat(101), null), 401, "UNAUTHORIZED");
    }

    @Test
    void createRenameDeleteValidationConflictsAndRelationPreservation() {
        String original = term("原名");
        String renamed = term("新名");
        String other = term("另一名");
        JsonNode created = createTermOk(ADMIN_CATEGORIES, "  " + original + "  ");
        String id = created.path("id").asText();
        assertEquals(original, created.path("name").asText(), "name trimmed on create");

        // Validation: unknown/missing/extra fields, wrong types, empty/too long names.
        for (String base : List.of(ADMIN_CATEGORIES, ADMIN_TAGS)) {
            List<String> badBodies = List.of(
                    "{}",
                    "{\"name\":\"\"}",
                    "{\"name\":\"   \"}",
                    "{\"name\":\"" + "x".repeat(41) + "\"}",
                    "{\"name\":123}",
                    "{\"name\":null}",
                    "{\"name\":\"ok\",\"extra\":1}",
                    "{\"name\":[\"a\"]}",
                    "not-json");
            for (String bad : badBodies) {
                assertError(postRaw(base, bad, org.springframework.http.MediaType.APPLICATION_JSON, adminToken), 400, "VALIDATION_ERROR");
            }
            assertError(postRaw(base, "{\"name\":\"" + termPrefix + "-x\"}", org.springframework.http.MediaType.TEXT_PLAIN, adminToken),
                    415, "UNSUPPORTED_MEDIA_TYPE");
            assertError(postJson(base, Map.of("name", "a".repeat(41)), adminToken), 400, "VALIDATION_ERROR");
            assertError(postJson(base, Map.of("name", " "), adminToken), 400, "VALIDATION_ERROR");
            // 40 characters is the inclusive boundary (Unicode code points, emoji counts as one).
            String fortyEmoji = "😀".repeat(40);
            ResponseEntity<JsonNode> boundary = postJson(base, Map.of("name", fortyEmoji), adminToken);
            assertEquals(201, boundary.getStatusCode().value(), "40 code point name accepted");
            assertEquals(fortyEmoji, boundary.getBody().path("name").asText());
            String boundaryId = boundary.getBody().path("id").asText();
            assertError(postJson(base, Map.of("name", fortyEmoji), adminToken), 409, "TERM_CONFLICT");
            assertEquals(204, deleteJson(base + "/" + boundaryId, adminToken).getStatusCode().value());
            assertError(postJson(base, Map.of("name", "e".repeat(41)), adminToken), 400, "VALIDATION_ERROR");
        }

        // Duplicate create -> 409 TERM_CONFLICT; also case-insensitive duplicate under the DB collation.
        assertError(postJson(ADMIN_CATEGORIES, Map.of("name", original), adminToken), 409, "TERM_CONFLICT");
        assertError(postJson(ADMIN_CATEGORIES, Map.of("name", original.toUpperCase()), adminToken), 409, "TERM_CONFLICT");
        assertEquals(201, postJson(ADMIN_TAGS, Map.of("name", term("重复标签")), adminToken)
                .getStatusCode().value(), "first tag create succeeds");
        assertError(postJson(ADMIN_TAGS, Map.of("name", term("重复标签")), adminToken), 409, "TERM_CONFLICT");
        JsonNode otherCat = createTermOk(ADMIN_CATEGORIES, other);
        String otherId = otherCat.path("id").asText();
        assertError(postJson(ADMIN_CATEGORIES, Map.of("name", other), adminToken), 409, "TERM_CONFLICT");
        assertError(postJson(ADMIN_CATEGORIES, Map.of("name", "  " + other + "  "), adminToken), 409, "TERM_CONFLICT");

        // Create a draft article referencing both the category and a tag to verify rename preservation.
        String tagName = term("改名标签");
        String tagRenamed = term("改名标签新");
        JsonNode tag = createTermOk(ADMIN_TAGS, tagName);
        String tagId = tag.path("id").asText();
        JsonNode article = createArticleOk(slug("rename-keep"), "改名保留 " + runToken, "正文", null,
                original, List.of(tagName), "DRAFT");
        String articleId = article.path("id").asText();
        assertEquals(id, article.path("category").path("id").asText());
        assertEquals(tagId, article.path("tags").get(0).path("id").asText());

        // Invalid bodies / ids on rename.
        assertError(putJson(ADMIN_CATEGORIES + "/" + id, Map.of(), adminToken), 400, "VALIDATION_ERROR");
        assertError(putJson(ADMIN_CATEGORIES + "/" + id, Map.of("name", "a".repeat(41)), adminToken),
                400, "VALIDATION_ERROR");
        assertError(putJson(ADMIN_CATEGORIES + "/" + id, Map.of("name", "ok", "extra", "x"), adminToken),
                400, "VALIDATION_ERROR");
        assertError(putJson(ADMIN_CATEGORIES + "/abc", Map.of("name", renamed), adminToken), 400, "VALIDATION_ERROR");
        assertError(putJson(ADMIN_CATEGORIES + "/99999999999999999999999", Map.of("name", renamed), adminToken),
                400, "VALIDATION_ERROR");
        assertError(putJson(ADMIN_CATEGORIES + "/999999999", Map.of("name", renamed), adminToken),
                404, "TERM_NOT_FOUND");
        assertError(putJson(ADMIN_TAGS + "/999999999", Map.of("name", renamed), adminToken), 404, "TERM_NOT_FOUND");
        assertError(putJson(ADMIN_TAGS + "/abc", Map.of("name", renamed), adminToken), 400, "VALIDATION_ERROR");
        assertError(putJson(ADMIN_CATEGORIES + "/" + id + "?x=1", Map.of("name", renamed), adminToken),
                400, "VALIDATION_ERROR");
        // Renaming to another existing term's name -> 409 TERM_CONFLICT; original name stays.
        assertError(putJson(ADMIN_CATEGORIES + "/" + id, Map.of("name", other), adminToken), 409, "TERM_CONFLICT");
        assertEquals(original, jdbcTemplate.queryForObject(
                "SELECT name FROM category WHERE id = ?", String.class, Long.valueOf(id)));
        assertError(putJson(ADMIN_CATEGORIES + "/" + id, Map.of("name", other.toUpperCase()), adminToken),
                409, "TERM_CONFLICT");

        // Rename succeeds in place, preserves relation and reports the reference count.
        ResponseEntity<JsonNode> renamedResp = putJson(ADMIN_CATEGORIES + "/" + id,
                Map.of("name", "  " + renamed + "  "), adminToken);
        assertEquals(200, renamedResp.getStatusCode().value(), "rename status");
        assertTermShape(renamedResp.getBody());
        assertEquals(id, renamedResp.getBody().path("id").asText(), "id unchanged");
        assertEquals(renamed, renamedResp.getBody().path("name").asText(), "name trimmed");
        assertEquals(1, renamedResp.getBody().path("articleCount").asLong(), "rename returns reference count");
        JsonNode articleAfter = getJson(ADMIN_ARTICLES + "/" + articleId, adminToken).getBody();
        assertEquals(id, articleAfter.path("category").path("id").asText(), "relation preserved");
        assertEquals(renamed, articleAfter.path("category").path("name").asText(), "article sees new name");
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM article_tag WHERE article_id = ? AND tag_id = ?",
                Integer.class, Long.valueOf(articleId), Long.valueOf(tagId)), "tag relation untouched");
        // Renaming to the same (own) name is a no-op, not a conflict.
        ResponseEntity<JsonNode> sameName = putJson(ADMIN_CATEGORIES + "/" + id,
                Map.of("name", renamed), adminToken);
        assertEquals(200, sameName.getStatusCode().value(), "same-name rename allowed");
        assertEquals(renamed, sameName.getBody().path("name").asText());
        // Tag rename likewise preserves article_tag and updates article detail.
        ResponseEntity<JsonNode> tagRenamedResp = putJson(ADMIN_TAGS + "/" + tagId,
                Map.of("name", tagRenamed), adminToken);
        assertEquals(200, tagRenamedResp.getStatusCode().value());
        assertEquals(tagRenamed, tagRenamedResp.getBody().path("name").asText());
        assertEquals(1, tagRenamedResp.getBody().path("articleCount").asLong());
        JsonNode articleAfterTag = getJson(ADMIN_ARTICLES + "/" + articleId, adminToken).getBody();
        assertEquals(tagId, articleAfterTag.path("tags").get(0).path("id").asText());
        assertEquals(tagRenamed, articleAfterTag.path("tags").get(0).path("name").asText());

        // The renamed terms are now the ones referenced by the article: delete -> 409 TERM_IN_USE.
        assertError(deleteJson(ADMIN_CATEGORIES + "/" + id, adminToken), 409, "TERM_IN_USE");
        assertError(deleteJson(ADMIN_TAGS + "/" + tagId, adminToken), 409, "TERM_IN_USE");
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM category WHERE id = ?", Integer.class, Long.valueOf(id)));

        // Unreferenced term delete -> 204 no body; other term with same name can be created afterwards.
        ResponseEntity<JsonNode> deletedOther = deleteJson(ADMIN_CATEGORIES + "/" + otherId, adminToken);
        assertEquals(204, deletedOther.getStatusCode().value(), "delete unreferenced category");
        assertNull(deletedOther.getBody(), "204 has no body");
        assertError(deleteJson(ADMIN_CATEGORIES + "/" + otherId, adminToken), 404, "TERM_NOT_FOUND");
        assertError(deleteJson(ADMIN_TAGS + "/999999999", adminToken), 404, "TERM_NOT_FOUND");
        assertError(deleteJson(ADMIN_CATEGORIES + "/abc", adminToken), 400, "VALIDATION_ERROR");
        assertError(deleteJson(ADMIN_CATEGORIES + "/" + otherId + "?x=1", adminToken), 400, "VALIDATION_ERROR");
        // Zero-reference tag delete.
        String unusedTag = createTermOk(ADMIN_TAGS, term("可删标签")).path("id").asText();
        assertEquals(204, deleteJson(ADMIN_TAGS + "/" + unusedTag, adminToken).getStatusCode().value());
        assertError(deleteJson(ADMIN_TAGS + "/" + unusedTag, adminToken), 404, "TERM_NOT_FOUND");

        // After the article is deleted the terms become unreferenced and can be deleted.
        assertEquals(204, deleteJson(ADMIN_ARTICLES + "/" + articleId, adminToken).getStatusCode().value());
        assertEquals(204, deleteJson(ADMIN_CATEGORIES + "/" + id, adminToken).getStatusCode().value());
        assertEquals(204, deleteJson(ADMIN_TAGS + "/" + tagId, adminToken).getStatusCode().value());
    }

    @Test
    void draftArticleDeleteRulesDoNotCascadeMediaOrTerms() {
        String catName = term("删除文章分类");
        String tagName = term("删除文章标签");
        String keepCat = term("保留分类");
        JsonNode cat = createTermOk(ADMIN_CATEGORIES, catName);
        JsonNode tag = createTermOk(ADMIN_TAGS, tagName);
        createTermOk(ADMIN_CATEGORIES, keepCat);

        // Upload media referenced only by the draft article.
        ResponseEntity<JsonNode> uploaded = uploadPng(uniqueName("draft-delete.png"), 2, 2);
        assertEquals(201, uploaded.getStatusCode().value());
        String mediaId = uploaded.getBody().path("id").asText();
        String mediaUrl = uploaded.getBody().path("url").asText();
        String mediaKey = keyFromUrl(mediaUrl);

        String draftSlug = slug("deletable");
        JsonNode draft = createArticleOk(draftSlug, "可删草稿 " + runToken,
                "![图](" + mediaUrl + ")", null, catName, List.of(tagName), "DRAFT");
        String draftId = draft.path("id").asText();

        // Delete draft -> 204 no body; row and relations gone; public 404.
        ResponseEntity<JsonNode> deleted = deleteJson(ADMIN_ARTICLES + "/" + draftId, adminToken);
        assertEquals(204, deleted.getStatusCode().value(), "delete draft status");
        assertNull(deleted.getBody(), "204 has no body");
        assertError(getJson(ADMIN_ARTICLES + "/" + draftId, adminToken), 404, "ARTICLE_NOT_FOUND");
        assertError(getJson("/api/v1/articles/" + draftSlug, null), 404, "ARTICLE_NOT_FOUND");
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM article WHERE id = ?", Integer.class, Long.valueOf(draftId)));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM article_tag WHERE article_id = ?", Integer.class, Long.valueOf(draftId)),
                "article_tag relations removed with article");
        assertError(deleteJson(ADMIN_ARTICLES + "/" + draftId, adminToken), 404, "ARTICLE_NOT_FOUND");
        assertError(deleteJson(ADMIN_ARTICLES + "/999999999", adminToken), 404, "ARTICLE_NOT_FOUND");
        assertError(deleteJson(ADMIN_ARTICLES + "/abc", adminToken), 400, "VALIDATION_ERROR");

        // Terms are not cascaded: still present with zero references now.
        JsonNode adminCats = getJson(ADMIN_CATEGORIES + "?q=" + query(catName), adminToken).getBody();
        assertPageShape(adminCats, 1, 20, 1);
        assertEquals(cat.path("id").asText(), adminCats.path("items").get(0).path("id").asText());
        assertEquals(0, adminCats.path("items").get(0).path("articleCount").asLong(), "count drops after delete");
        JsonNode adminTags = getJson(ADMIN_TAGS + "?q=" + query(tagName), adminToken).getBody();
        assertEquals(0, adminTags.path("items").get(0).path("articleCount").asLong(), "tag kept with zero count");

        // The retained snapshot is private. The underlying media still exists until explicitly deleted.
        assertEquals(404, getMediaBytes(mediaUrl).getStatusCode().value(), "snapshot-only media is private");
        assertNotNull(storageService.get(mediaKey), "stored object survives draft delete");
        assertEquals(204, deleteJson(ADMIN_MEDIA + "/" + mediaId, adminToken).getStatusCode().value(),
                "unreferenced media deletable after draft removal");
        assertNull(storageService.get(mediaKey), "media object removed after explicit delete");

        // Published article cannot be deleted: 409 ARTICLE_PUBLISHED; withdraw first then delete.
        String pubSlug = slug("published-guard");
        JsonNode published = createArticleOk(pubSlug, "已发布文章 " + runToken, "正文", null,
                catName, List.of(tagName), "PUBLISHED");
        String publishedId = published.path("id").asText();
        ResponseEntity<JsonNode> blocked = deleteJson(ADMIN_ARTICLES + "/" + publishedId, adminToken);
        assertError(blocked, 409, "ARTICLE_PUBLISHED");
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM article WHERE id = ?", Integer.class, Long.valueOf(publishedId)),
                "published article still present");
        assertEquals(200, getJson("/api/v1/articles/" + pubSlug, null).getStatusCode().value(),
                "published article still public");
        // Withdraw through the edit endpoint, then delete succeeds.
        JsonNode withdrawn = updateArticleOk(publishedId, pubSlug, "已发布文章 " + runToken, "正文", null,
                catName, List.of(tagName), "DRAFT");
        assertEquals("DRAFT", withdrawn.path("status").asText());
        assertEquals(204, deleteJson(ADMIN_ARTICLES + "/" + publishedId, adminToken).getStatusCode().value(),
                "withdrawn draft deletable");
        assertError(getJson(ADMIN_ARTICLES + "/" + publishedId, adminToken), 404, "ARTICLE_NOT_FOUND");
        assertError(getJson("/api/v1/articles/" + pubSlug, null), 404, "ARTICLE_NOT_FOUND");
        // Keeping category untouched while other terms exist.
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM category WHERE name = ?", Integer.class, keepCat));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM article WHERE slug LIKE ?", Integer.class, slugPrefix + "%"));
    }

    @Test
    void adminTaxonomyAndArticleDeletePermissionsRequireAdminBearer() {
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
        String body = "{\"name\":\"" + term("权限名") + "\"}";

        List<Map.Entry<String, String>> endpoints = List.of(
                Map.entry("GET", ADMIN_CATEGORIES),
                Map.entry("GET", ADMIN_TAGS),
                Map.entry("POST", ADMIN_CATEGORIES),
                Map.entry("POST", ADMIN_TAGS),
                Map.entry("PUT", ADMIN_CATEGORIES + "/1"),
                Map.entry("PUT", ADMIN_TAGS + "/1"),
                Map.entry("DELETE", ADMIN_CATEGORIES + "/1"),
                Map.entry("DELETE", ADMIN_TAGS + "/1"),
                Map.entry("DELETE", ADMIN_ARTICLES + "/1"));

        for (Map.Entry<String, String> endpoint : endpoints) {
            String method = endpoint.getKey();
            String path = endpoint.getValue();
            // 401: missing token, malformed token, expired ADMIN token.
            assertError(exchange(method, path, body, null), 401, "UNAUTHORIZED");
            assertError(exchange(method, path, body, "not-a-jwt"), 401, "UNAUTHORIZED");
            assertError(exchange(method, path, body, expiredAdminToken), 401, "UNAUTHORIZED");
            // 403: valid USER-role token.
            assertError(exchange(method, path, body, userToken), 403, "FORBIDDEN");
        }
        // Invalid tokens never created anything.
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM category WHERE name = ?", Integer.class, term("权限名")));
        assertEquals(0, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM category WHERE name = ?", Integer.class, term("权限名")),
                "forbidden requests wrote nothing");
        // ADMIN succeeds on list.
        assertEquals(200, getJson(ADMIN_CATEGORIES, adminToken).getStatusCode().value());
        assertEquals(200, getJson(ADMIN_TAGS, adminToken).getStatusCode().value());
    }

    @Test
    void openApiDocumentsTaxonomyAndArticleDeleteContracts() {
        ResponseEntity<JsonNode> docsResponse = getJson("/v3/api-docs", null);
        assertEquals(200, docsResponse.getStatusCode().value(), "api-docs status");
        JsonNode docs = docsResponse.getBody();
        assertNotNull(docs);
        JsonNode paths = docs.path("paths");

        assertTrue(paths.path("/api/v1/admin/categories").has("get"), "admin categories GET documented");
        assertTrue(paths.path("/api/v1/admin/categories").has("post"), "admin categories POST documented");
        assertTrue(paths.path("/api/v1/admin/tags").has("get"), "admin tags GET documented");
        assertTrue(paths.path("/api/v1/admin/tags").has("post"), "admin tags POST documented");
        for (String base : List.of("/api/v1/admin/categories", "/api/v1/admin/tags")) {
            assertTrue(paths.path(base + "/{id}").has("put"), base + " PUT documented");
            assertTrue(paths.path(base + "/{id}").has("delete"), base + " DELETE documented");
            for (JsonNode operation : List.of(
                    paths.path(base).path("get"), paths.path(base).path("post"),
                    paths.path(base + "/{id}").path("put"), paths.path(base + "/{id}").path("delete"))) {
                assertTrue(operation.has("security"), "admin taxonomy operation declares bearer security");
                assertTrue(operation.path("security").toString().contains("bearerAuth"),
                        "admin taxonomy operation references bearerAuth");
            }
        }
        assertTrue(paths.path("/api/v1/admin/articles/{id}").has("delete"),
                "admin article DELETE documented");
        JsonNode articleDelete = paths.path("/api/v1/admin/articles/{id}").path("delete");
        assertTrue(articleDelete.has("security"), "article delete declares bearer security");
        assertTrue(articleDelete.path("security").toString().contains("bearerAuth"));
        assertTrue(docs.path("components").path("schemas").has("CountedTerm"), "CountedTerm schema documented");
    }

    @Test
    void newErrorCodesHaveChineseEnglishAndJapaneseMessages() {
        String missingId = "999999999";
        ResponseEntity<JsonNode> zhNotFound = deleteJson(ADMIN_CATEGORIES + "/" + missingId, adminToken);
        assertError(zhNotFound, 404, "TERM_NOT_FOUND");
        assertEquals("分类或标签不存在", zhNotFound.getBody().path("message").asText());
        ResponseEntity<JsonNode> enNotFound = deleteJsonWithLanguage(ADMIN_TAGS + "/" + missingId, adminToken, "en");
        assertError(enNotFound, 404, "TERM_NOT_FOUND");
        assertEquals("Category or tag not found", enNotFound.getBody().path("message").asText());
        ResponseEntity<JsonNode> jaNotFound = deleteJsonWithLanguage(ADMIN_CATEGORIES + "/" + missingId, adminToken, "ja");
        assertError(jaNotFound, 404, "TERM_NOT_FOUND");
        assertEquals("カテゴリまたはタグが見つかりません", jaNotFound.getBody().path("message").asText());

        String name = term("文案冲突");
        createTermOk(ADMIN_TAGS, name);
        ResponseEntity<JsonNode> zhConflict = postJson(ADMIN_TAGS, Map.of("name", name), adminToken);
        assertError(zhConflict, 409, "TERM_CONFLICT");
        assertEquals("分类或标签名称已存在", zhConflict.getBody().path("message").asText());
        ResponseEntity<JsonNode> enConflict = postWithLanguage(ADMIN_TAGS, Map.of("name", name), adminToken, "en");
        assertError(enConflict, 409, "TERM_CONFLICT");
        assertEquals("Category or tag name already exists", enConflict.getBody().path("message").asText());
        ResponseEntity<JsonNode> jaConflict = postWithLanguage(ADMIN_TAGS, Map.of("name", name), adminToken, "ja");
        assertError(jaConflict, 409, "TERM_CONFLICT");
        assertEquals("カテゴリまたはタグ名は既に存在します", jaConflict.getBody().path("message").asText());

        String catName = term("文案占用");
        JsonNode cat = createTermOk(ADMIN_CATEGORIES, catName);
        JsonNode draft = createArticleOk(slug("i18n-use"), "文案占用文章 " + runToken, "正文", null,
                catName, null, "DRAFT");
        ResponseEntity<JsonNode> zhInUse = deleteJson(ADMIN_CATEGORIES + "/" + cat.path("id").asText(), adminToken);
        assertError(zhInUse, 409, "TERM_IN_USE");
        assertEquals("分类或标签正被文章引用", zhInUse.getBody().path("message").asText());
        ResponseEntity<JsonNode> enInUse = deleteJsonWithLanguage(
                ADMIN_CATEGORIES + "/" + cat.path("id").asText(), adminToken, "en");
        assertError(enInUse, 409, "TERM_IN_USE");
        assertEquals("Category or tag is in use by articles", enInUse.getBody().path("message").asText());
        ResponseEntity<JsonNode> jaInUse = deleteJsonWithLanguage(
                ADMIN_CATEGORIES + "/" + cat.path("id").asText(), adminToken, "ja");
        assertError(jaInUse, 409, "TERM_IN_USE");
        assertEquals("カテゴリまたはタグは記事で使用されています", jaInUse.getBody().path("message").asText());

        JsonNode published = updateArticleOk(draft.path("id").asText(), slug("i18n-use"),
                "文案占用文章 " + runToken, "正文", null, catName, null, "PUBLISHED");
        ResponseEntity<JsonNode> zhPublished = deleteJson(ADMIN_ARTICLES + "/" + published.path("id").asText(),
                adminToken);
        assertError(zhPublished, 409, "ARTICLE_PUBLISHED");
        assertEquals("已发布文章需先撤回后才能删除", zhPublished.getBody().path("message").asText());
        ResponseEntity<JsonNode> enPublished = deleteJsonWithLanguage(
                ADMIN_ARTICLES + "/" + published.path("id").asText(), adminToken, "en");
        assertError(enPublished, 409, "ARTICLE_PUBLISHED");
        assertEquals("Published articles must be withdrawn before deletion", enPublished.getBody().path("message").asText());
        ResponseEntity<JsonNode> jaPublished = deleteJsonWithLanguage(
                ADMIN_ARTICLES + "/" + published.path("id").asText(), adminToken, "ja");
        assertError(jaPublished, 409, "ARTICLE_PUBLISHED");
        assertEquals("公開中の記事は撤回してから削除してください", jaPublished.getBody().path("message").asText());
    }

    private ResponseEntity<JsonNode> deleteJsonWithLanguage(String path, String token, String language) {
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        if (token != null) {
            headers.setBearerAuth(token);
        }
        headers.set("Accept-Language", language);
        return rest.exchange(java.net.URI.create(rootUri() + path), org.springframework.http.HttpMethod.DELETE,
                new org.springframework.http.HttpEntity<>(headers), JsonNode.class);
    }

    private ResponseEntity<JsonNode> postWithLanguage(String path, Object body, String token, String language) {
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        headers.set("Accept-Language", language);
        return rest.exchange(java.net.URI.create(rootUri() + path), org.springframework.http.HttpMethod.POST,
                new org.springframework.http.HttpEntity<>(body, headers), JsonNode.class);
    }

    private ResponseEntity<JsonNode> exchange(String method, String path, String body, String token) {
        org.springframework.http.HttpHeaders headers = new org.springframework.http.HttpHeaders();
        if (body != null) {
            headers.setContentType(org.springframework.http.MediaType.APPLICATION_JSON);
        }
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return rest.exchange(java.net.URI.create(rootUri() + path),
                org.springframework.http.HttpMethod.valueOf(method),
                new org.springframework.http.HttpEntity<>(body, headers), JsonNode.class);
    }

    @Test
    void concurrentCreateRenameAndDeleteRemainConsistent() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(3);
        try {
            // Concurrent creates of the same name: exactly one 201, others 409 TERM_CONFLICT.
            for (String base : List.of(ADMIN_CATEGORIES, ADMIN_TAGS)) {
                String name = term("并发创建-" + base.substring(base.length() - 1));
                CyclicBarrier barrier = new CyclicBarrier(3);
                List<Future<Integer>> futures = new ArrayList<>();
                for (int i = 0; i < 3; i++) {
                    futures.add(pool.submit(() -> {
                        barrier.await(10, TimeUnit.SECONDS);
                        ResponseEntity<JsonNode> response = postJson(base, Map.of("name", name), adminToken);
                        if (response.getStatusCode().value() == 409) {
                            assertEquals("TERM_CONFLICT", response.getBody().path("code").asText());
                        }
                        return response.getStatusCode().value();
                    }));
                }
                int created = 0;
                int conflicted = 0;
                for (Future<Integer> future : futures) {
                    int status = future.get(30, TimeUnit.SECONDS);
                    if (status == 201) {
                        created++;
                    } else if (status == 409) {
                        conflicted++;
                    } else {
                        throw new AssertionError("unexpected concurrent create status " + status);
                    }
                }
                assertEquals(1, created, "exactly one concurrent create succeeds for " + base);
                assertEquals(2, conflicted, "others conflict for " + base);
                String table = base.endsWith("categories") ? "category" : "tag";
                assertEquals(1, jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM " + table + " WHERE name = ?", Integer.class, name));
            }

            // Concurrent renames of two terms to the same name: one 200, one 409, no duplicate.
            String first = term("并发改名甲");
            String second = term("并发改名乙");
            String target = term("并发改名目标");
            String firstId = createTermOk(ADMIN_CATEGORIES, first).path("id").asText();
            String secondId = createTermOk(ADMIN_CATEGORIES, second).path("id").asText();
            CyclicBarrier renameBarrier = new CyclicBarrier(2);
            Future<ResponseEntity<JsonNode>> r1 = pool.submit(() -> {
                renameBarrier.await(10, TimeUnit.SECONDS);
                return putJson(ADMIN_CATEGORIES + "/" + firstId, Map.of("name", target), adminToken);
            });
            Future<ResponseEntity<JsonNode>> r2 = pool.submit(() -> {
                renameBarrier.await(10, TimeUnit.SECONDS);
                return putJson(ADMIN_CATEGORIES + "/" + secondId, Map.of("name", target), adminToken);
            });
            int s1 = r1.get(30, TimeUnit.SECONDS).getStatusCode().value();
            int s2 = r2.get(30, TimeUnit.SECONDS).getStatusCode().value();
            List<Integer> statuses = new ArrayList<>(List.of(s1, s2));
            statuses.sort(Integer::compareTo);
            assertEquals(List.of(200, 409), statuses, "one rename wins, the other conflicts");
            assertEquals(1, jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM category WHERE name = ?", Integer.class, target), "no duplicate name");
            assertEquals(1, jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM category WHERE name IN (?, ?)", Integer.class, first, second),
                    "loser keeps its original name");

            // Concurrent article create (resolving category+tag by name) vs admin delete of those
            // unreferenced terms: either the article wins (delete 409, reference valid) or the
            // delete wins (article re-creates the term and references the new row). Never dangling.
            for (int iteration = 0; iteration < 8; iteration++) {
                int iter = iteration;
                String raceCatName = term("竞态分类-" + iteration);
                String raceTagName = term("竞态标签-" + iteration);
                String raceSlugBase = slug("race-article-" + iteration);
                JsonNode createdCat = createTermOk(ADMIN_CATEGORIES, raceCatName);
                JsonNode createdTag = createTermOk(ADMIN_TAGS, raceTagName);
                String existingCatId = createdCat.path("id").asText();
                String existingTagId = createdTag.path("id").asText();

                CyclicBarrier race = new CyclicBarrier(2);
                Future<ResponseEntity<JsonNode>> articleFuture = pool.submit(() -> {
                    race.await(10, TimeUnit.SECONDS);
                    return postJson(ADMIN_ARTICLES, articlePayload(raceSlugBase, "竞态文章 " + iter,
                            "正文", null, raceCatName, List.of(raceTagName), "DRAFT"), adminToken);
                });
                Future<ResponseEntity<JsonNode>> deleteFuture = pool.submit(() -> {
                    race.await(10, TimeUnit.SECONDS);
                    return deleteJson(ADMIN_CATEGORIES + "/" + existingCatId, adminToken);
                });
                ResponseEntity<JsonNode> articleResponse = articleFuture.get(30, TimeUnit.SECONDS);
                ResponseEntity<JsonNode> deleteResponse = deleteFuture.get(30, TimeUnit.SECONDS);
                assertEquals(201, articleResponse.getStatusCode().value(),
                        "article create must succeed (resolves/recreates terms by name), iteration " + iteration);
                int deleteStatus = deleteResponse.getStatusCode().value();
                assertTrue(deleteStatus == 204 || deleteStatus == 409,
                        "delete returns 204 or 409 TERM_IN_USE, got " + deleteStatus);
                if (deleteStatus == 409) {
                    assertEquals("TERM_IN_USE", deleteResponse.getBody().path("code").asText());
                }
                String categoryIdUsed = articleResponse.getBody().path("category").path("id").asText();
                String tagIdUsed = articleResponse.getBody().path("tags").get(0).path("id").asText();
                // The referenced category/tag rows must exist with the expected names.
                assertEquals(raceCatName, jdbcTemplate.queryForObject(
                        "SELECT name FROM category WHERE id = ?", String.class, Long.valueOf(categoryIdUsed)));
                assertEquals(raceTagName, jdbcTemplate.queryForObject(
                        "SELECT name FROM tag WHERE id = ?", String.class, Long.valueOf(tagIdUsed)));
                if (deleteStatus == 204) {
                    // Original row was deleted before the article resolved the name -> a new row was created.
                    assertNotEquals(existingCatId, categoryIdUsed, "recreated category has a new id");
                    assertEquals(raceTagName, jdbcTemplate.queryForObject(
                            "SELECT name FROM tag WHERE id = ?", String.class, Long.valueOf(existingTagId)),
                            "unraced tag is the originally created row");
                } else {
                    assertEquals(existingCatId, categoryIdUsed, "article kept the existing category row");
                    assertEquals(existingTagId, tagIdUsed, "article kept the existing tag row");
                }
            }

            // Concurrent publish vs delete on the same draft: never deletes a published article and
            // never leaves a row the publish claimed to update when the delete won.
            for (int iteration = 0; iteration < 8; iteration++) {
                int iter = iteration;
                String pubRaceSlug = slug("race-publish-" + iteration);
                JsonNode draft = createArticleOk(pubRaceSlug, "发布删除竞态 " + iteration, "正文", null,
                        null, null, "DRAFT");
                String existingDraftId = draft.path("id").asText();
                CyclicBarrier race = new CyclicBarrier(2);
                Future<ResponseEntity<JsonNode>> publishFuture = pool.submit(() -> {
                    race.await(10, TimeUnit.SECONDS);
                    return putJson(ADMIN_ARTICLES + "/" + existingDraftId, articlePayload(pubRaceSlug,
                            "发布删除竞态 " + iter, "正文", null, null, null, "PUBLISHED"), adminToken);
                });
                Future<ResponseEntity<JsonNode>> deleteFuture = pool.submit(() -> {
                    race.await(10, TimeUnit.SECONDS);
                    return deleteJson(ADMIN_ARTICLES + "/" + existingDraftId, adminToken);
                });
                ResponseEntity<JsonNode> publishResponse = publishFuture.get(30, TimeUnit.SECONDS);
                ResponseEntity<JsonNode> deleteResponse = deleteFuture.get(30, TimeUnit.SECONDS);
                int publishStatus = publishResponse.getStatusCode().value();
                int deleteStatus = deleteResponse.getStatusCode().value();
                Integer rows = jdbcTemplate.queryForObject(
                        "SELECT COUNT(*) FROM article WHERE id = ?", Integer.class, Long.valueOf(existingDraftId));
                if (deleteStatus == 204) {
                    assertEquals(0, rows, "deleted row is gone");
                    assertTrue(publishStatus == 404 || publishStatus == 409 || publishStatus == 200,
                            "publish result " + publishStatus);
                    if (publishStatus == 200) {
                        // Publish committed first then delete should have been rejected; this branch
                        // is impossible because delete checks status under the row lock.
                        throw new AssertionError("delete succeeded although publish committed first");
                    }
                } else {
                    assertEquals(409, deleteStatus, "delete of a published article is rejected");
                    assertEquals("ARTICLE_PUBLISHED", deleteResponse.getBody().path("code").asText());
                    assertEquals(200, publishStatus, "publish committed and won the race");
                    assertEquals(1, rows, "published article retained");
                    assertEquals("PUBLISHED", jdbcTemplate.queryForObject(
                            "SELECT status FROM article WHERE id = ?", String.class, Long.valueOf(existingDraftId)));
                }
            }
        } finally {
            pool.shutdownNow();
        }
    }
}
