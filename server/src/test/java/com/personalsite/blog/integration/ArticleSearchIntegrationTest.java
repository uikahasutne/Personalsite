package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.support.LocalTestEnvironment;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;

import java.time.LocalDateTime;
import java.util.ArrayList;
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
class ArticleSearchIntegrationTest extends ArticleIntegrationSupport {

    @Test
    void ngramMatchesTitleExcerptAndBody() {
        // Disjoint Chinese words and suffix alphabets keep the three tokens free of shared ngrams.
        String titleToken = "麒麟" + "73190528";
        String excerptToken = "貔貅" + "qxzvbnmk";
        String bodyToken = "饕餮" + "fyusdgjl";

        createArticleOk(slug("title"), titleToken, "正文没有目标词", "普通摘要内容",
                null, null, "PUBLISHED");
        createArticleOk(slug("excerpt"), "普通标题一", "正文没有目标词", excerptToken,
                null, null, "PUBLISHED");
        createArticleOk(slug("body"), "普通标题二", "正文包含 " + bodyToken + " 的内容", "普通摘要内容",
                null, null, "PUBLISHED");

        assertUniqueSearchHit(titleToken, slug("title"));
        assertUniqueSearchHit(excerptToken, slug("excerpt"));
        assertUniqueSearchHit(bodyToken, slug("body"));

        // Trimmed query behaves identically.
        JsonNode trimmed = get(ARTICLES + "?q=" + query("  " + bodyToken + "  ")).getBody();
        assertPageShape(trimmed, 1, 20, 1);
        assertEquals(slug("body"), trimmed.path("items").get(0).path("slug").asText());

        // The body-only hit proves title/excerpt did not carry the token.
        JsonNode bodyArticle = get(ADMIN_ARTICLES + "?q=" + query(bodyToken), adminToken).getBody();
        JsonNode bodyItem = bodyArticle.path("items").get(0);
        assertFalse(bodyItem.path("title").asText().contains(bodyToken));
        assertFalse(bodyItem.path("excerpt").asText().contains(bodyToken));

        // English matching is case-insensitive under utf8mb4_0900_ai_ci.
        String englishSlug = slug("english");
        createArticleOk(englishSlug, "MySQL Guide", "Database indexing notes",
                "Plain English summary", null, null, "PUBLISHED");
        JsonNode english = get(ARTICLES + "?q=mysql&size=100").getBody();
        assertTrue(slugs(english).contains(englishSlug), "case-insensitive English search");
    }

    @Test
    void singleCharStopwordsAndSymbolsUseEscapedLiteralFallback() {
        String singleSlug = slug("single-char");
        createArticleOk(singleSlug, "单字测试", "单字出现：龙。", "中文单字摘要",
                null, null, "PUBLISHED");
        assertEquals(0, ngramMatchCount("龙"), "ngram token_size=2 cannot match a single character");
        JsonNode singleResult = get(ARTICLES + "?q=" + query("龙") + "&size=100").getBody();
        assertTrue(slugs(singleResult).contains(singleSlug), "literal fallback finds single character");
        JsonNode absentSingle = get(ARTICLES + "?q=" + query("龘") + "&size=100").getBody();
        assertFalse(slugs(absentSingle).contains(singleSlug));

        String stopwordSlug = slug("stopword");
        createArticleOk(stopwordSlug, "停用词测试", "stopword marker at word",
                "普通摘要", null, null, "PUBLISHED");
        assertEquals(0, ngramMatchCount("at"), "ngram stopword 2-gram yields no fulltext match");
        JsonNode stopwordResult = get(ARTICLES + "?q=at&size=100").getBody();
        assertTrue(slugs(stopwordResult).contains(stopwordSlug), "literal fallback finds stopword string");

        String symbolSlug = slug("symbol");
        createArticleOk(symbolSlug, "符号测试", "symbols C++ and A+B",
                "普通摘要", null, null, "PUBLISHED");
        assertEquals(0, ngramMatchCount("C++"), "ngram ignores C++ punctuation tokens");
        JsonNode symbolResult = get(ARTICLES + "?q=" + query("C++") + "&size=100").getBody();
        assertTrue(slugs(symbolResult).contains(symbolSlug), "literal fallback finds C++");
    }

    @Test
    void wildcardCharactersAreLiteralAndNeverWidenResults() {
        String wildcardSlug = slug("wildcard");
        String distractorSlug = slug("wildcard-distractor");
        createArticleOk(wildcardSlug, "百分号 100%",
                "literal a_b and 100% plus wow!", "普通摘要", null, null, "PUBLISHED");
        createArticleOk(distractorSlug, "百分号 1000",
                "literal axb and 1000 plus zzz", "普通摘要", null, null, "PUBLISHED");

        JsonNode all = get(ARTICLES + "?size=100").getBody();
        long allTotal = all.path("total").asLong();
        assertTrue(allTotal >= 2);
        assertTrue(slugs(all).contains(wildcardSlug));
        assertTrue(slugs(all).contains(distractorSlug));

        for (String wildcardQuery : List.of("100%", "a_b", "%", "_", "!")) {
            JsonNode result = get(ARTICLES + "?q=" + query(wildcardQuery) + "&size=100").getBody();
            List<String> found = slugs(result);
            assertTrue(found.contains(wildcardSlug), "literal match for query: " + wildcardQuery);
            assertFalse(found.contains(distractorSlug),
                    "wildcard query must not widen to distractor: " + wildcardQuery);
            assertTrue(result.path("total").asLong() < allTotal,
                    "wildcard query must not match every published article: " + wildcardQuery);
        }

        JsonNode bang = get(ARTICLES + "?q=" + query("wow!") + "&size=100").getBody();
        assertTrue(slugs(bang).contains(wildcardSlug));
        assertFalse(slugs(bang).contains(distractorSlug));
    }

    @Test
    void draftsAndWithdrawnArticlesAreHiddenFromPublicSearchAndAdminCanFilterThem() {
        String draftToken = "草稿密语" + "84920173";
        String draftSlug = slug("search-draft");
        createArticleOk(draftSlug, "检索草稿", "内容 " + draftToken, null,
                null, null, "DRAFT");

        JsonNode publicDraft = get(ARTICLES + "?q=" + query(draftToken) + "&size=100").getBody();
        assertPageShape(publicDraft, 1, 100, 0);
        assertEquals(0, publicDraft.path("items").size());

        JsonNode adminAll = get(ADMIN_ARTICLES + "?q=" + query(draftToken), adminToken).getBody();
        assertPageShape(adminAll, 1, 20, 1);
        assertEquals("DRAFT", adminAll.path("items").get(0).path("status").asText());
        assertPageShape(get(ADMIN_ARTICLES + "?q=" + query(draftToken) + "&status=DRAFT", adminToken).getBody(),
                1, 20, 1);
        assertPageShape(get(ADMIN_ARTICLES + "?q=" + query(draftToken) + "&status=PUBLISHED", adminToken).getBody(),
                1, 20, 0);

        String withdrawnToken = "撤回暗号" + "wqplzxcv";
        String publishedSlug = slug("search-withdraw");
        String markdown = "内容 " + withdrawnToken;
        JsonNode created = createArticleOk(publishedSlug, "撤回文章", markdown, null,
                null, null, "PUBLISHED");
        String articleId = created.path("id").asText();

        JsonNode publicPublished = get(ARTICLES + "?q=" + query(withdrawnToken) + "&size=100").getBody();
        assertPageShape(publicPublished, 1, 100, 1);
        assertEquals(publishedSlug, publicPublished.path("items").get(0).path("slug").asText());
        assertPageShape(get(ADMIN_ARTICLES + "?q=" + query(withdrawnToken) + "&status=PUBLISHED", adminToken).getBody(),
                1, 20, 1);

        updateArticleOk(articleId, publishedSlug, "撤回文章", markdown, null,
                null, null, "DRAFT");

        JsonNode publicAfterWithdraw = get(ARTICLES + "?q=" + query(withdrawnToken) + "&size=100").getBody();
        assertPageShape(publicAfterWithdraw, 1, 100, 0);
        assertTrue(publicAfterWithdraw.path("items").isEmpty());
        JsonNode adminAfterWithdraw = get(ADMIN_ARTICLES + "?q=" + query(withdrawnToken), adminToken).getBody();
        assertPageShape(adminAfterWithdraw, 1, 20, 1);
        assertEquals("DRAFT", adminAfterWithdraw.path("items").get(0).path("status").asText());
        assertPageShape(get(ADMIN_ARTICLES + "?q=" + query(withdrawnToken) + "&status=PUBLISHED", adminToken).getBody(),
                1, 20, 0);
        assertPageShape(get(ADMIN_ARTICLES + "?q=" + query(withdrawnToken) + "&status=DRAFT", adminToken).getBody(),
                1, 20, 1);
    }

    @Test
    void searchPaginatesAndIntersectsCategoryTagMonthFilters() {
        String category = term("搜索分页分类");
        String tag = term("搜索分页标签");
        String token = "分页搜索" + runToken;
        List<String> createdSlugs = new ArrayList<>();
        for (int i = 1; i <= 5; i++) {
            String articleSlug = slug("search-page-" + i);
            List<String> tags = i <= 3 ? List.of(tag) : null;
            JsonNode created = createArticleOk(articleSlug, "搜索分页" + i + runToken,
                    "内容 " + token, null, category, tags, "PUBLISHED");
            createdSlugs.add(articleSlug);
            LocalDateTime fixed = LocalDateTime.of(2099, 6, 1, 0, 0, i);
            setPublishedAt(articleSlug, fixed);
            jdbcTemplate.update("UPDATE article SET updated_at = ? WHERE id = ?",
                    fixed, Long.valueOf(created.path("id").asText()));
        }
        String categoryId = get(ADMIN_ARTICLES + "?q=" + query(token), adminToken).getBody()
                .path("items").get(0).path("category").path("id").asText();
        JsonNode adminForTag = get(ADMIN_ARTICLES + "?q=" + query(token), adminToken).getBody();
        String tagId = null;
        for (JsonNode item : adminForTag.path("items")) {
            if (!item.path("tags").isEmpty()) {
                tagId = item.path("tags").get(0).path("id").asText();
                break;
            }
        }
        assertNotNull(tagId, "tag id resolved from admin payload");

        String p1 = createdSlugs.get(0);
        String p2 = createdSlugs.get(1);
        String p3 = createdSlugs.get(2);
        String p4 = createdSlugs.get(3);
        String p5 = createdSlugs.get(4);

        JsonNode page1 = get(ARTICLES + "?q=" + query(token) + "&size=2&page=1").getBody();
        assertPageShape(page1, 1, 2, 5);
        assertEquals(List.of(p5, p4), slugs(page1));
        assertSummaryShape(page1.path("items").get(0));
        JsonNode page2 = get(ARTICLES + "?q=" + query(token) + "&size=2&page=2").getBody();
        assertPageShape(page2, 2, 2, 5);
        assertEquals(List.of(p3, p2), slugs(page2));
        JsonNode page3 = get(ARTICLES + "?q=" + query(token) + "&size=2&page=3").getBody();
        assertPageShape(page3, 3, 2, 5);
        assertEquals(List.of(p1), slugs(page3));
        JsonNode page4 = get(ARTICLES + "?q=" + query(token) + "&size=2&page=4").getBody();
        assertPageShape(page4, 4, 2, 5);
        assertTrue(page4.path("items").isEmpty());

        JsonNode intersection = get(ARTICLES + "?q=" + query(token) + "&categoryId=" + categoryId
                + "&tagId=" + tagId + "&month=2099-06&size=10").getBody();
        assertPageShape(intersection, 1, 10, 3);
        assertEquals(List.of(p3, p2, p1), slugs(intersection));
        assertPageShape(get(ARTICLES + "?q=" + query(token) + "&categoryId=" + categoryId
                + "&tagId=" + tagId + "&month=2099-07").getBody(), 1, 20, 0);

        JsonNode adminPage2 = get(ADMIN_ARTICLES + "?q=" + query(token) + "&size=2&page=2", adminToken).getBody();
        assertPageShape(adminPage2, 2, 2, 5);
        assertEquals(List.of(p3, p2), slugs(adminPage2));
        for (JsonNode item : adminPage2.path("items")) {
            assertAdminSummaryShape(item);
        }
    }

    @Test
    void contiguousKeywordExcludesPartialBigramOverlapMatches() {
        String keyword = "麒麟甲虫7391";
        String targetSlug = slug("overlap-target");
        createArticleOk(targetSlug, "完整关键词", "开头 " + keyword + " 结尾", "完整摘要",
                null, null, "PUBLISHED");
        createArticleOk(slug("overlap-prefix"), "仅前缀", "只有 麒麟 与 甲虫 分开出现", "普通摘要",
                null, null, "PUBLISHED");
        createArticleOk(slug("overlap-middle"), "仅中段", "只有 甲虫 单独出现", "普通摘要",
                null, null, "PUBLISHED");
        createArticleOk(slug("overlap-suffix"), "仅后缀", "只有 7391 单独出现", "普通摘要",
                null, null, "PUBLISHED");
        createArticleOk(slug("overlap-ends"), "两端重叠", "麒麟与7391不连续出现", "普通摘要",
                null, null, "PUBLISHED");

        long ngramOnly = ngramMatchCount(keyword);
        assertTrue(ngramOnly >= 2,
                "NATURAL LANGUAGE ngram alone matches partial-overlap rows, got: " + ngramOnly);

        JsonNode publicResult = get(ARTICLES + "?q=" + query(keyword) + "&size=100").getBody();
        assertPageShape(publicResult, 1, 100, 1);
        assertEquals(List.of(targetSlug), slugs(publicResult),
                "contiguous keyword must not return partial bigram-overlap articles");
        assertSummaryShape(publicResult.path("items").get(0));

        JsonNode adminResult = get(ADMIN_ARTICLES + "?q=" + query(keyword), adminToken).getBody();
        assertPageShape(adminResult, 1, 20, 1);
        assertEquals(List.of(targetSlug), slugs(adminResult),
                "admin search uses the same contiguous keyword semantics");
    }

    @Test
    void operatorLikeAndPunctuationQueriesNeverFail() {
        createArticleOk(slug("operators"), "符号边界", "symbols + - * ( ) @ ~ < > \" ' \\ end",
                "普通摘要", null, null, "PUBLISHED");
        for (String queryText : List.of(
                "\"", "'", "\\", "+", "-", "*", "(", ")", "@", "~", "<", ">",
                "a\"b", "c\\d", "+foo", "-bar", "*baz", "@dist", "~qux", "(paren)", "<tag>")) {
            ResponseEntity<JsonNode> response = get(ARTICLES + "?q=" + query(queryText) + "&size=5");
            assertEquals(200, response.getStatusCode().value(),
                    "search must not fail for operator-like input: " + queryText);
            assertNotNull(response.getBody());
            assertTrue(response.getBody().has("items"), "page body returned");
        }
    }

    private void assertUniqueSearchHit(String uniqueToken, String expectedSlug) {
        JsonNode page = get(ARTICLES + "?q=" + query(uniqueToken)).getBody();
        assertPageShape(page, 1, 20, 1);
        JsonNode item = page.path("items").get(0);
        assertSummaryShape(item);
        assertEquals(expectedSlug, item.path("slug").asText());
        List<String> ngramSlugs = ngramMatchSlugs(uniqueToken);
        assertTrue(ngramSlugs.contains(expectedSlug), "ngram FULLTEXT index matches " + uniqueToken);
    }

    private long ngramMatchCount(String query) {
        Long count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM article WHERE status = 'PUBLISHED' "
                        + "AND MATCH(title, excerpt, markdown) AGAINST (? IN NATURAL LANGUAGE MODE)",
                Long.class, query);
        return count == null ? 0 : count;
    }

    private List<String> ngramMatchSlugs(String query) {
        return jdbcTemplate.queryForList(
                "SELECT slug FROM article WHERE status = 'PUBLISHED' "
                        + "AND MATCH(title, excerpt, markdown) AGAINST (? IN NATURAL LANGUAGE MODE) ORDER BY id",
                String.class, query);
    }
}
