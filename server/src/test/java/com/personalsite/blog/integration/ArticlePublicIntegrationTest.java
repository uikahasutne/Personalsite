package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.support.LocalTestEnvironment;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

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
class ArticlePublicIntegrationTest extends ArticleIntegrationSupport {

    @Test
    void draftIsInvisibleOnPublicSurfacesAndAdminCanReadIt() {
        JsonNode archivesBefore = get("/api/v1/archives").getBody();
        String category = term("草稿分类");
        String tag = term("草稿标签");
        String slug = slug("draft");
        String title = "草稿标题" + runToken;
        String markdown = "# 草稿\n\n这是草稿中文正文 " + runToken;

        JsonNode created = createArticleOk(slug, title, markdown, null, category, List.of(tag), "DRAFT");
        assertAdminDetailShape(created);
        assertEquals("DRAFT", created.path("status").asText());
        assertTrue(created.path("publishedAt").isNull(), "draft publishedAt is null");
        assertEquals(0, created.path("viewCount").asLong());
        assertEquals(markdown, created.path("markdown").asText());
        assertFalse(created.path("excerpt").asText().isBlank());
        assertFalse(created.path("excerpt").asText().contains("#"));

        String id = created.path("id").asText();
        String categoryId = created.path("category").path("id").asText();
        String tagId = created.path("tags").get(0).path("id").asText();

        assertError(get(ARTICLES + "/" + slug), 404, "ARTICLE_NOT_FOUND");
        JsonNode list = get(ARTICLES + "?q=" + query(title)).getBody();
        assertPageShape(list, 1, 20, 0);
        assertEquals(0, list.path("items").size());

        assertPageShape(get(ARTICLES + "?categoryId=" + categoryId).getBody(), 1, 20, 0);
        assertPageShape(get(ARTICLES + "?tagId=" + tagId).getBody(), 1, 20, 0);
        assertFalse(termIds(get("/api/v1/categories").getBody()).contains(categoryId),
                "zero-article category excluded");
        assertFalse(termIds(get("/api/v1/tags").getBody()).contains(tagId),
                "zero-article tag excluded");
        assertEquals(archivesBefore, get("/api/v1/archives").getBody(), "draft is not archived");

        assertError(postNoBody(ARTICLES + "/" + slug + "/views"), 404, "ARTICLE_NOT_FOUND");
        Integer views = jdbcTemplate.queryForObject(
                "SELECT view_count FROM article WHERE slug = ?", Integer.class, slug);
        assertEquals(0, views, "draft view count untouched");

        JsonNode adminDraft = get(ADMIN_ARTICLES + "?q=" + query(title) + "&status=DRAFT", adminToken).getBody();
        assertPageShape(adminDraft, 1, 20, 1);
        JsonNode adminSummary = adminDraft.path("items").get(0);
        assertAdminSummaryShape(adminSummary);
        assertEquals(slug, adminSummary.path("slug").asText());
        assertEquals("DRAFT", adminSummary.path("status").asText());
        assertTrue(adminSummary.path("publishedAt").isNull());

        JsonNode adminPublished = get(ADMIN_ARTICLES + "?q=" + query(title) + "&status=PUBLISHED", adminToken).getBody();
        assertPageShape(adminPublished, 1, 20, 0);

        ResponseEntity<JsonNode> adminDetail = get(ADMIN_ARTICLES + "/" + id, adminToken);
        assertEquals(200, adminDetail.getStatusCode().value());
        assertAdminDetailShape(adminDetail.getBody());
        assertEquals(markdown, adminDetail.getBody().path("markdown").asText());
        assertEquals("DRAFT", adminDetail.getBody().path("status").asText());
        assertTrue(adminDetail.getBody().path("publishedAt").isNull());
    }

    @Test
    void publishedLifecyclePreservesPublishTimeAndDrivesPublicVisibilityAndCounts() throws Exception {
        String category = term("生命周期分类");
        String tag = term("生命周期标签");
        String slug = slug("lifecycle");
        String title = "生命周期标题" + runToken;
        String markdown = "# 生命周期\n\n初始正文 " + runToken;

        JsonNode created = createArticleOk(slug, title, markdown, null, category, List.of(tag), "DRAFT");
        String id = created.path("id").asText();
        String categoryId = created.path("category").path("id").asText();
        String tagId = created.path("tags").get(0).path("id").asText();
        assertNull(findTerm(get("/api/v1/categories").getBody(), categoryId));
        assertNull(findTerm(get("/api/v1/tags").getBody(), tagId));

        JsonNode published = updateArticleOk(id, slug, title, markdown, "手动摘要", category, List.of(tag), "PUBLISHED");
        assertAdminDetailShape(published);
        assertEquals("PUBLISHED", published.path("status").asText());
        assertFalse(published.path("publishedAt").isNull(), "publishedAt set on publish");
        Instant publishedAt1 = Instant.parse(published.path("publishedAt").asText());
        Instant updatedAt1 = Instant.parse(published.path("updatedAt").asText());

        JsonNode categoryEntry = findTerm(get("/api/v1/categories").getBody(), categoryId);
        assertNotNull(categoryEntry, "published category appears");
        assertEquals(Set.of("id", "name", "articleCount"), fieldNames(categoryEntry), "CountedTerm fields");
        assertEquals(categoryId, categoryEntry.path("id").asText());
        assertEquals(category, categoryEntry.path("name").asText());
        assertEquals(1, categoryEntry.path("articleCount").asLong());
        JsonNode tagEntry = findTerm(get("/api/v1/tags").getBody(), tagId);
        assertNotNull(tagEntry, "published tag appears");
        assertEquals(Set.of("id", "name", "articleCount"), fieldNames(tagEntry), "CountedTerm fields");
        assertEquals(1, tagEntry.path("articleCount").asLong());

        ResponseEntity<JsonNode> detailResponse = get(ARTICLES + "/" + slug);
        assertEquals(200, detailResponse.getStatusCode().value(), "published detail visible");
        JsonNode detail = detailResponse.getBody();
        assertDetailShape(detail);
        assertEquals("手动摘要", detail.path("excerpt").asText());
        assertEquals(markdown, detail.path("markdown").asText());
        assertEquals(categoryId, detail.path("category").path("id").asText());
        assertEquals(1, detail.path("tags").size());
        assertEquals(publishedAt1, Instant.parse(detail.path("publishedAt").asText()));
        assertEquals(0, detail.path("viewCount").asLong());

        JsonNode publicList = get(ARTICLES + "?q=" + query(title)).getBody();
        assertPageShape(publicList, 1, 20, 1);
        assertEquals(slug, publicList.path("items").get(0).path("slug").asText());
        assertSummaryShape(publicList.path("items").get(0));

        JsonNode adminList = get(ADMIN_ARTICLES + "?q=" + query(title), adminToken).getBody();
        assertPageShape(adminList, 1, 20, 1);
        assertEquals("PUBLISHED", adminList.path("items").get(0).path("status").asText());

        Thread.sleep(25L);
        JsonNode edited = updateArticleOk(id, slug, title + "改", markdown + "\n补充段落", "手动摘要2",
                category, List.of(tag), "PUBLISHED");
        assertEquals("PUBLISHED", edited.path("status").asText());
        assertEquals(publishedAt1, Instant.parse(edited.path("publishedAt").asText()),
                "editing a published article keeps publishedAt");
        assertTrue(Instant.parse(edited.path("updatedAt").asText()).isAfter(updatedAt1),
                "edit advances updatedAt");
        assertEquals(title + "改", edited.path("title").asText());
        assertEquals(markdown + "\n补充段落", edited.path("markdown").asText());
        assertEquals("手动摘要2", edited.path("excerpt").asText());

        Thread.sleep(25L);
        JsonNode withdrawn = updateArticleOk(id, slug, title + "改", markdown + "\n补充段落",
                null, category, List.of(tag), "DRAFT");
        assertEquals("DRAFT", withdrawn.path("status").asText());
        assertTrue(withdrawn.path("publishedAt").isNull(), "withdraw clears publishedAt");

        assertError(get(ARTICLES + "/" + slug), 404, "ARTICLE_NOT_FOUND");
        JsonNode afterWithdraw = get(ARTICLES + "?q=" + query(title + "改")).getBody();
        assertPageShape(afterWithdraw, 1, 20, 0);
        assertNull(findTerm(get("/api/v1/categories").getBody(), categoryId),
                "zero-article category excluded after withdraw");
        assertNull(findTerm(get("/api/v1/tags").getBody(), tagId),
                "zero-article tag excluded after withdraw");
        JsonNode adminAfterWithdraw = get(ADMIN_ARTICLES + "/" + id, adminToken).getBody();
        assertEquals("DRAFT", adminAfterWithdraw.path("status").asText());
        assertTrue(adminAfterWithdraw.path("publishedAt").isNull());
        assertNotNull(adminAfterWithdraw.path("markdown").asText());

        Thread.sleep(25L);
        JsonNode republished = updateArticleOk(id, slug, title + "改", markdown + "\n补充段落",
                null, category, List.of(tag), "PUBLISHED");
        assertEquals("PUBLISHED", republished.path("status").asText());
        Instant publishedAt2 = Instant.parse(republished.path("publishedAt").asText());
        assertTrue(publishedAt2.isAfter(publishedAt1), "republish starts a new publish time");
        JsonNode detailAfterRepublish = get(ARTICLES + "/" + slug).getBody();
        assertEquals(publishedAt2, Instant.parse(detailAfterRepublish.path("publishedAt").asText()));
        assertNotNull(findTerm(get("/api/v1/categories").getBody(), categoryId));
        assertNotNull(findTerm(get("/api/v1/tags").getBody(), tagId));
    }

    @Test
    void publicListSupportsIntersectingFiltersPaginationAndRejectsInvalidParams() {
        String category = term("列表分类");
        String tag1 = term("列表标签1");
        String tag2 = term("列表标签2");
        String searchToken = "查询暗语" + "73190528";

        JsonNode a1 = createArticleOk(slug("a1"), "列表一" + runToken, "body a1", null,
                category, List.of(tag1), "PUBLISHED");
        JsonNode a2 = createArticleOk(slug("a2"), "列表二" + runToken, "body " + searchToken, null,
                category, List.of(tag1, tag2), "PUBLISHED");
        JsonNode a3 = createArticleOk(slug("a3"), "列表三" + runToken, "body a3", null,
                category, List.of(tag2), "PUBLISHED");
        JsonNode a4 = createArticleOk(slug("a4"), "列表四" + runToken, "body a4", null,
                category, List.of(tag1), "PUBLISHED");
        JsonNode a5 = createArticleOk(slug("a5"), "列表五" + runToken, "body a5", null,
                category, null, "PUBLISHED");

        String categoryId = a1.path("category").path("id").asText();
        String tag1Id = a1.path("tags").get(0).path("id").asText();
        String tag2Id = a2.path("tags").get(1).path("id").asText();
        setPublishedAt(slug("a1"), LocalDateTime.of(2099, 1, 1, 0, 0, 1));
        setPublishedAt(slug("a2"), LocalDateTime.of(2099, 1, 1, 0, 0, 2));
        setPublishedAt(slug("a3"), LocalDateTime.of(2099, 1, 1, 0, 0, 3));
        setPublishedAt(slug("a4"), LocalDateTime.of(2099, 1, 1, 0, 0, 4));
        setPublishedAt(slug("a5"), LocalDateTime.of(2099, 1, 1, 0, 0, 5));

        JsonNode page1 = get(ARTICLES + "?categoryId=" + categoryId + "&size=2&page=1").getBody();
        assertPageShape(page1, 1, 2, 5);
        assertEquals(List.of(slug("a5"), slug("a4")), slugs(page1));
        assertSummaryShape(page1.path("items").get(0));
        assertEquals("2099-01-01T00:00:05Z", page1.path("items").get(0).path("publishedAt").asText());

        JsonNode page2 = get(ARTICLES + "?categoryId=" + categoryId + "&size=2&page=2").getBody();
        assertPageShape(page2, 2, 2, 5);
        assertEquals(List.of(slug("a3"), slug("a2")), slugs(page2));

        JsonNode page3 = get(ARTICLES + "?categoryId=" + categoryId + "&size=2&page=3").getBody();
        assertPageShape(page3, 3, 2, 5);
        assertEquals(List.of(slug("a1")), slugs(page3));

        JsonNode page4 = get(ARTICLES + "?categoryId=" + categoryId + "&size=2&page=4").getBody();
        assertPageShape(page4, 4, 2, 5);
        assertTrue(page4.path("items").isEmpty());

        JsonNode byTag1 = get(ARTICLES + "?tagId=" + tag1Id + "&size=10").getBody();
        assertPageShape(byTag1, 1, 10, 3);
        assertEquals(List.of(slug("a4"), slug("a2"), slug("a1")), slugs(byTag1));

        JsonNode byTag2 = get(ARTICLES + "?tagId=" + tag2Id + "&size=10").getBody();
        assertPageShape(byTag2, 1, 10, 2);
        assertEquals(List.of(slug("a3"), slug("a2")), slugs(byTag2));

        JsonNode intersection = get(ARTICLES + "?categoryId=" + categoryId + "&tagId=" + tag1Id
                + "&month=2099-01&size=10").getBody();
        assertPageShape(intersection, 1, 10, 3);
        assertEquals(List.of(slug("a4"), slug("a2"), slug("a1")), slugs(intersection));

        JsonNode withSearch = get(ARTICLES + "?categoryId=" + categoryId + "&tagId=" + tag2Id
                + "&month=2099-01&q=" + query(searchToken) + "&size=10").getBody();
        assertPageShape(withSearch, 1, 10, 1);
        assertEquals(List.of(slug("a2")), slugs(withSearch));

        assertPageShape(get(ARTICLES + "?categoryId=" + categoryId + "&month=2098-12").getBody(), 1, 20, 0);
        assertPageShape(get(ARTICLES + "?categoryId=" + categoryId + "&month=2099-02").getBody(), 1, 20, 0);

        JsonNode emptyParams = get(ARTICLES + "?page=&size=&q=&categoryId=&tagId=&month=").getBody();
        assertEquals(1, emptyParams.path("page").asInt());
        assertEquals(20, emptyParams.path("size").asInt());
        assertTrue(emptyParams.path("total").asLong() >= 5);

        JsonNode maxSize = get(ARTICLES + "?categoryId=" + categoryId + "&size=100").getBody();
        assertPageShape(maxSize, 1, 100, 5);

        for (String invalidQuery : List.of(
                "page=0", "page=abc", "page=-1",
                "size=0", "size=101", "size=abc",
                "categoryId=abc", "tagId=-1", "categoryId=1.5",
                "month=2026-13", "month=2026-1", "month=abcd-ef",
                "q=" + "x".repeat(101))) {
            assertError(get(ARTICLES + "?" + invalidQuery), 400, "VALIDATION_ERROR");
        }
    }

    @Test
    void archivesUseAsiaShanghaiMonthsAndExcludeDraftsAndWithdrawn() {
        String p1 = slug("arch-feb");
        String p2 = slug("arch-jan-late");
        String p3 = slug("arch-jan-early");
        createPublishedOk(p1, "归档一月跨月" + runToken, "body");
        JsonNode p2Created = createPublishedOk(p2, "归档一月末" + runToken, "body");
        createPublishedOk(p3, "归档一月初" + runToken, "body");
        setPublishedAt(p1, LocalDateTime.of(2099, 1, 31, 16, 30, 0, 123_000_000));
        setPublishedAt(p2, LocalDateTime.of(2099, 1, 31, 15, 59, 59, 999_000_000));
        setPublishedAt(p3, LocalDateTime.of(2099, 1, 10, 0, 0, 0));

        JsonNode archives = get("/api/v1/archives").getBody();
        assertNotNull(archives);
        assertTrue(archives.isArray());
        String previousMonth = null;
        boolean seenJan = false;
        boolean seenFeb = false;
        for (JsonNode entry : archives) {
            assertEquals(Set.of("month", "articleCount"), fieldNames(entry), "archive entry fields");
            String month = entry.path("month").asText();
            assertTrue(month.matches("\\d{4}-\\d{2}"), "month format YYYY-MM");
            assertTrue(entry.path("articleCount").isNumber(), "articleCount number");
            if (previousMonth != null) {
                assertTrue(previousMonth.compareTo(month) >= 0, "months descending");
            }
            previousMonth = month;
            if ("2099-01".equals(month)) {
                seenJan = true;
                assertEquals(2, entry.path("articleCount").asLong(), "2099-01 count");
            }
            if ("2099-02".equals(month)) {
                seenFeb = true;
                assertEquals(1, entry.path("articleCount").asLong(), "2099-02 count");
            }
        }
        assertTrue(seenJan, "2099-01 archive present");
        assertTrue(seenFeb, "2099-02 archive present");

        JsonNode janList = get(ARTICLES + "?month=2099-01&size=100").getBody();
        assertPageShape(janList, 1, 100, 2);
        assertEquals(List.of(p2, p3), slugs(janList));
        JsonNode febList = get(ARTICLES + "?month=2099-02&size=100").getBody();
        assertPageShape(febList, 1, 100, 1);
        assertEquals(List.of(p1), slugs(febList));

        JsonNode archivesBeforeDraft = get("/api/v1/archives").getBody();
        createDraftOk(slug("arch-draft"), "归档草稿" + runToken, "body " + runToken);
        assertEquals(archivesBeforeDraft, get("/api/v1/archives").getBody(), "draft not archived");

        String p2Id = p2Created.path("id").asText();
        updateArticleOk(p2Id, p2, "归档一月末" + runToken, "body", null, null, null, "DRAFT");
        JsonNode archivesAfterWithdraw = get("/api/v1/archives").getBody();
        JsonNode janAfter = null;
        for (JsonNode entry : archivesAfterWithdraw) {
            if ("2099-01".equals(entry.path("month").asText())) {
                janAfter = entry;
            }
        }
        assertNotNull(janAfter, "january still has p3");
        assertEquals(1, janAfter.path("articleCount").asLong(), "withdrawn article leaves archive");
        JsonNode janAfterList = get(ARTICLES + "?month=2099-01&size=100").getBody();
        assertPageShape(janAfterList, 1, 100, 1);
        assertEquals(List.of(p3), slugs(janAfterList));
        assertPageShape(get(ARTICLES + "?month=2098-01").getBody(), 1, 20, 0);
    }

    @Test
    void detailProvidesPreviousNextAndRelatedWithTagPriority() {
        String category = term("详情分类");
        String otherCategory = term("详情其他分类");
        String t1 = term("详情标签1");
        String t2 = term("详情标签2");
        String t9 = term("详情标签9");

        createArticleOk(slug("unrelated"), "无关文章" + runToken, "body", null, otherCategory, List.of(t9), "PUBLISHED");
        createArticleOk(slug("sibling"), "同类文章" + runToken, "body", null, category, null, "PUBLISHED");
        createArticleOk(slug("old"), "旧文章" + runToken, "body", null, category, List.of(t1, t2), "PUBLISHED");
        createArticleOk(slug("mid"), "中文章" + runToken, "body", null, category, List.of(t1), "PUBLISHED");
        createArticleOk(slug("new"), "新文章" + runToken, "body", null, category, List.of(t1), "PUBLISHED");
        createArticleOk(slug("detail-draft"), "草稿相关" + runToken, "body", null, category,
                List.of(t1, t2), "DRAFT");

        setPublishedAt(slug("unrelated"), LocalDateTime.of(2099, 2, 1, 0, 0, 0));
        setPublishedAt(slug("sibling"), LocalDateTime.of(2099, 2, 28, 0, 0, 0));
        setPublishedAt(slug("old"), LocalDateTime.of(2099, 3, 1, 0, 0, 0));
        setPublishedAt(slug("mid"), LocalDateTime.of(2099, 3, 2, 0, 0, 0));
        setPublishedAt(slug("new"), LocalDateTime.of(2099, 3, 3, 0, 0, 0));

        JsonNode mid = get(ARTICLES + "/" + slug("mid")).getBody();
        assertDetailShape(mid);
        assertLink(mid.path("previous"), slug("old"), "旧文章" + runToken);
        assertLink(mid.path("next"), slug("new"), "新文章" + runToken);
        List<String> midRelated = relatedSlugs(mid);
        assertEquals(3, midRelated.size());
        assertEquals(List.of(slug("new"), slug("old"), slug("sibling")), midRelated);

        JsonNode old = get(ARTICLES + "/" + slug("old")).getBody();
        assertLink(old.path("previous"), slug("sibling"), "同类文章" + runToken);
        assertLink(old.path("next"), slug("mid"), "中文章" + runToken);
        List<String> oldRelated = relatedSlugs(old);
        assertEquals(List.of(slug("new"), slug("mid"), slug("sibling")), oldRelated);
        assertFalse(oldRelated.contains(slug("old")), "related excludes self");
        assertFalse(oldRelated.contains(slug("detail-draft")), "related excludes drafts");
        assertFalse(oldRelated.contains(slug("unrelated")), "related ignores unrelated tag/category");

        JsonNode newest = get(ARTICLES + "/" + slug("new")).getBody();
        assertTrue(newest.path("next").isNull(), "newest of our future-dated fixtures has no next");
        assertLink(newest.path("previous"), slug("mid"), "中文章" + runToken);
        assertEquals(List.of(slug("mid"), slug("old"), slug("sibling")), relatedSlugs(newest));

        JsonNode unrelated = get(ARTICLES + "/" + slug("unrelated")).getBody();
        assertTrue(unrelated.path("related").isEmpty(), "no related when no shared tag/category");
        assertLink(unrelated.path("next"), slug("sibling"), "同类文章" + runToken);

        assertError(get(ARTICLES + "/" + slug("detail-draft")), 404, "ARTICLE_NOT_FOUND");
    }

    @Test
    void relatedPrefersTagsCapsAtFourAndFallsBackToCategory() {
        String category = term("相关分类");
        String tag = term("相关标签");
        createArticleOk(slug("rel-target"), "相关目标" + runToken, "body", null, category, List.of(tag), "PUBLISHED");
        setPublishedAt(slug("rel-target"), LocalDateTime.of(2099, 5, 10, 0, 0, 0));

        String[] peerNames = {"p1", "p2", "p3", "p4", "p5"};
        for (int i = 0; i < peerNames.length; i++) {
            String peerSlug = slug("rel-" + peerNames[i]);
            createArticleOk(peerSlug, "标签同伴" + i + runToken, "body", null, null, List.of(tag), "PUBLISHED");
            setPublishedAt(peerSlug, LocalDateTime.of(2099, 5, 1 + i, 0, 0, 0));
        }
        createArticleOk(slug("rel-category-only"), "同类无标签" + runToken, "body", null,
                category, null, "PUBLISHED");
        setPublishedAt(slug("rel-category-only"), LocalDateTime.of(2099, 5, 20, 0, 0, 0));

        JsonNode target = get(ARTICLES + "/" + slug("rel-target")).getBody();
        List<String> related = relatedSlugs(target);
        assertEquals(4, related.size(), "related capped at four");
        assertEquals(List.of(
                slug("rel-p5"), slug("rel-p4"), slug("rel-p3"), slug("rel-p2")), related,
                "four newest same-tag published articles ordered by publishedAt desc");
        assertFalse(related.contains(slug("rel-category-only")), "tag matches fill the cap before category");
        assertFalse(related.contains(slug("rel-target")), "self excluded");

        createArticleOk(slug("rel-lonely"), "无标签同类" + runToken, "body", null,
                category, null, "PUBLISHED");
        setPublishedAt(slug("rel-lonely"), LocalDateTime.of(2099, 5, 30, 0, 0, 0));
        JsonNode lonely = get(ARTICLES + "/" + slug("rel-lonely")).getBody();
        assertEquals(List.of(slug("rel-category-only"), slug("rel-target")), relatedSlugs(lonely),
                "category fallback ordered by publishedAt desc without self");
    }

    @Test
    void viewsIncrementAtomicallyOnlyForPublished() throws Exception {
        String publishedSlug = slug("views");
        String publishedId = createPublishedOk(publishedSlug, "访问量文章" + runToken, "body").path("id").asText();

        assertEquals(0, get(ARTICLES + "/" + publishedSlug).getBody().path("viewCount").asLong(),
                "GET detail does not count");
        assertEquals(0, get(ARTICLES + "/" + publishedSlug).getBody().path("viewCount").asLong(),
                "repeated GET detail does not count");

        ResponseEntity<JsonNode> first = postNoBody(ARTICLES + "/" + publishedSlug + "/views");
        assertEquals(200, first.getStatusCode().value());
        assertEquals(Set.of("viewCount"), fieldNames(first.getBody()), "view response fields");
        assertEquals(1, first.getBody().path("viewCount").asLong());
        ResponseEntity<JsonNode> second = postNoBody(ARTICLES + "/" + publishedSlug + "/views");
        assertEquals(200, second.getStatusCode().value());
        assertEquals(2, second.getBody().path("viewCount").asLong());
        assertEquals(2, get(ARTICLES + "/" + publishedSlug).getBody().path("viewCount").asLong());
        assertEquals(2, get(ADMIN_ARTICLES + "/" + publishedId, adminToken).getBody().path("viewCount").asLong());

        String draftSlug = slug("views-draft");
        String draftId = createDraftOk(draftSlug, "草稿访问" + runToken, "body").path("id").asText();
        assertError(postNoBody(ARTICLES + "/" + draftSlug + "/views"), 404, "ARTICLE_NOT_FOUND");
        assertEquals(0, get(ADMIN_ARTICLES + "/" + draftId, adminToken).getBody().path("viewCount").asLong());
        assertError(postNoBody(ARTICLES + "/" + slug("views-missing") + "/views"), 404, "ARTICLE_NOT_FOUND");

        int concurrentRequests = 12;
        ExecutorService pool = Executors.newFixedThreadPool(6);
        try {
            List<Callable<Integer>> tasks = new ArrayList<>();
            for (int i = 0; i < concurrentRequests; i++) {
                tasks.add(() -> postNoBody(ARTICLES + "/" + publishedSlug + "/views").getStatusCode().value());
            }
            List<Future<Integer>> futures = pool.invokeAll(tasks);
            for (Future<Integer> future : futures) {
                assertEquals(200, future.get(), "concurrent view increment succeeds");
            }
        } finally {
            pool.shutdownNow();
        }
        assertEquals(2 + concurrentRequests,
                get(ARTICLES + "/" + publishedSlug).getBody().path("viewCount").asLong(),
                "atomic increment without lost updates");
        Integer dbViews = jdbcTemplate.queryForObject(
                "SELECT view_count FROM article WHERE slug = ?", Integer.class, publishedSlug);
        assertEquals(2 + concurrentRequests, dbViews);
    }

    private static void assertLink(JsonNode link, String expectedSlug, String expectedTitle) {
        assertNotNull(link);
        assertTrue(link.isObject(), "link is object");
        assertEquals(Set.of("slug", "title"), fieldNames(link), "link fields");
        assertEquals(expectedSlug, link.path("slug").asText());
        assertEquals(expectedTitle, link.path("title").asText());
    }

    private static List<String> relatedSlugs(JsonNode detail) {
        List<String> result = new ArrayList<>();
        for (JsonNode item : detail.path("related")) {
            assertSummaryShape(item);
            result.add(item.path("slug").asText());
        }
        return result;
    }

    private static Set<String> termIds(JsonNode list) {
        Set<String> ids = new HashSet<>();
        for (JsonNode item : list) {
            ids.add(item.path("id").asText());
        }
        return ids;
    }

    private static JsonNode findTerm(JsonNode list, String id) {
        for (JsonNode item : list) {
            if (id.equals(item.path("id").asText())) {
                return item;
            }
        }
        return null;
    }
}
