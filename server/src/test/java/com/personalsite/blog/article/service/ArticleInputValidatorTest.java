package com.personalsite.blog.article.service;

import com.personalsite.blog.article.domain.ArticleStatus;
import com.personalsite.blog.article.dto.ArticleEditRequest;
import com.personalsite.blog.common.error.ApiException;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ArticleInputValidatorTest {

    private static ArticleEditRequest request(String title, String slug, String markdown, String excerpt,
                                              String categoryName, List<String> tags, String status) {
        return new ArticleEditRequest(title, slug, markdown, excerpt, categoryName, tags, status);
    }

    private static void assertInvalid(ArticleEditRequest request) {
        ApiException ex = assertThrows(ApiException.class, () -> ArticleInputValidator.validate(request));
        assertEquals("VALIDATION_ERROR", ex.getCode());
        assertEquals(400, ex.getStatus().value());
    }

    @Test
    void acceptsMinimalDraftAndNormalizesFields() {
        NormalizedArticleInput input = ArticleInputValidator.validate(
                request("  标题  ", "valid-slug-1", "", null, "  分类  ",
                        Arrays.asList(" Java ", "Spring", "Java"), "DRAFT"));
        assertEquals("标题", input.title());
        assertEquals("valid-slug-1", input.slug());
        assertEquals("", input.markdown());
        assertEquals("标题", input.excerpt(), "empty excerpt falls back to plain-text summary");
        assertEquals("分类", input.categoryName());
        assertEquals(List.of("Java", "Spring"), input.tagNames(), "tags trimmed and deduplicated preserving order");
        assertEquals(ArticleStatus.DRAFT, input.status());
    }

    @Test
    void keepsMarkdownVerbatim() {
        String raw = "  # heading\n\nline with trailing spaces   \n";
        NormalizedArticleInput input = ArticleInputValidator.validate(
                request("title", "slug", raw, "manual excerpt", null, null, "DRAFT"));
        assertEquals(raw, input.markdown());
        assertEquals("manual excerpt", input.excerpt());
    }

    @Test
    void validatesTitle() {
        assertInvalid(request(null, "slug", "", null, null, null, "DRAFT"));
        assertInvalid(request("   ", "slug", "", null, null, null, "DRAFT"));
        assertInvalid(request("t".repeat(151), "slug", "", null, null, null, "DRAFT"));
        assertEquals(150, ArticleInputValidator.validate(
                request("t".repeat(150), "slug", "", null, null, null, "DRAFT")).title().length());
    }

    @Test
    void validatesSlugFormatAndLength() {
        assertInvalid(request("title", null, "", null, null, null, "DRAFT"));
        assertInvalid(request("title", "", "", null, null, null, "DRAFT"));
        assertInvalid(request("title", "UpperCase", "", null, null, null, "DRAFT"));
        assertInvalid(request("title", "under_score", "", null, null, null, "DRAFT"));
        assertInvalid(request("title", "with space", "", null, null, null, "DRAFT"));
        assertInvalid(request("title", "-leading", "", null, null, null, "DRAFT"));
        assertInvalid(request("title", "trailing-", "", null, null, null, "DRAFT"));
        assertInvalid(request("title", "double--dash", "", null, null, null, "DRAFT"));
        assertInvalid(request("title", "a".repeat(121), "", null, null, null, "DRAFT"));
        assertInvalid(request("title", "中文", "", null, null, null, "DRAFT"));
        for (String valid : List.of("a", "1", "a-b", "a1-b2-c3", "a".repeat(120))) {
            assertEquals(valid, ArticleInputValidator.validate(
                    request("title", valid, "", null, null, null, "DRAFT")).slug());
        }
    }

    @Test
    void validatesMarkdownLimitAndPublishRequirement() {
        String maxDraft = "m".repeat(500_000);
        assertEquals(maxDraft, ArticleInputValidator.validate(
                request("title", "slug", maxDraft, null, null, null, "DRAFT")).markdown());
        assertInvalid(request("title", "slug", "m".repeat(500_001), null, null, null, "DRAFT"));
        assertInvalid(request("title", "slug", "", null, null, null, "PUBLISHED"));
        assertInvalid(request("title", "slug", "   \n\t ", null, null, null, "PUBLISHED"));
        assertInvalid(request("title", "slug", null, null, null, null, "PUBLISHED"));
        assertEquals("", ArticleInputValidator.validate(
                request("title", "slug", null, null, null, null, "DRAFT")).markdown());
        assertEquals("x", ArticleInputValidator.validate(
                request("title", "slug", "x", null, null, null, "PUBLISHED")).markdown());
    }

    @Test
    void validatesExcerptAndGeneratesWhenEmpty() {
        assertInvalid(request("title", "slug", "md", "e".repeat(301), null, null, "DRAFT"));
        NormalizedArticleInput max = ArticleInputValidator.validate(
                request("title", "slug", "md", "e".repeat(300), null, null, "DRAFT"));
        assertEquals(300, max.excerpt().length());

        NormalizedArticleInput generated = ArticleInputValidator.validate(
                request("title", "slug", "# 标题\n\n正文内容", "   ", null, null, "PUBLISHED"));
        assertFalse(generated.excerpt().isBlank());
        assertTrue(generated.excerpt().contains("正文内容"));
        assertFalse(generated.excerpt().contains("#"));
    }

    @Test
    void validatesCategoryAndTags() {
        assertInvalid(request("title", "slug", "", null, "c".repeat(41), null, "DRAFT"));
        NormalizedArticleInput blankCategory = ArticleInputValidator.validate(
                request("title", "slug", "", null, "   ", null, "DRAFT"));
        assertNull(blankCategory.categoryName());
        NormalizedArticleInput maxCategory = ArticleInputValidator.validate(
                request("title", "slug", "", null, "c".repeat(40), null, "DRAFT"));
        assertEquals(40, maxCategory.categoryName().length());

        assertInvalid(request("title", "slug", "", null, null, List.of("t".repeat(41)), "DRAFT"));
        assertInvalid(request("title", "slug", "", null, null, List.of("   "), "DRAFT"));
        assertInvalid(request("title", "slug", "", null, null, Arrays.asList("ok", null), "DRAFT"));

        List<String> thirteen = new ArrayList<>();
        for (int i = 1; i <= 13; i++) {
            thirteen.add("tag-" + i);
        }
        assertInvalid(request("title", "slug", "", null, null, thirteen, "DRAFT"));

        List<String> twelveWithDuplicate = new ArrayList<>(
                Arrays.asList("tag-1", "tag-2", "tag-3", "tag-4", "tag-5", "tag-6",
                        "tag-7", "tag-8", "tag-9", "tag-10", "tag-11", "tag-12", "tag-1"));
        assertEquals(12, ArticleInputValidator.validate(
                request("title", "slug", "", null, null, twelveWithDuplicate, "DRAFT")).tagNames().size());
        assertEquals(1, ArticleInputValidator.validate(
                request("title", "slug", "", null, null, List.of("same", " same "), "DRAFT")).tagNames().size());
    }

    @Test
    void validatesStatusStrictly() {
        assertInvalid(request("title", "slug", "", null, null, null, null));
        assertInvalid(request("title", "slug", "", null, null, null, ""));
        assertInvalid(request("title", "slug", "", null, null, null, "draft"));
        assertInvalid(request("title", "slug", "", null, null, null, "ARCHIVED"));
        assertEquals(ArticleStatus.PUBLISHED, ArticleInputValidator.validate(
                request("title", "slug", "body", null, null, null, "PUBLISHED")).status());
    }
}
