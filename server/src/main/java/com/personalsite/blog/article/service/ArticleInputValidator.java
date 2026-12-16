package com.personalsite.blog.article.service;

import com.personalsite.blog.article.domain.ArticleStatus;
import com.personalsite.blog.article.dto.ArticleEditRequest;
import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.common.web.RequestParams;

import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Validates and normalizes the CORE article edit input. Every violation maps to the unified
 * 400 VALIDATION_ERROR; no partial state is ever persisted because validation runs first.
 */
public final class ArticleInputValidator {

    private static final Pattern SLUG_PATTERN = Pattern.compile("^[a-z0-9]+(-[a-z0-9]+)*$");
    private static final int MAX_TITLE = 150;
    private static final int MAX_SLUG = 120;
    private static final int MAX_MARKDOWN = 500_000;
    private static final int MAX_EXCERPT = 300;
    private static final int MAX_TERM_NAME = 40;
    private static final int MAX_TAGS = 12;

    private ArticleInputValidator() {
    }

    public static NormalizedArticleInput validate(ArticleEditRequest request) {
        if (request == null) {
            throw ApiException.validation();
        }
        String title = request.title() == null ? null : request.title().strip();
        if (title == null || title.isEmpty() || RequestParams.charCount(title) > MAX_TITLE) {
            throw ApiException.validation();
        }
        String slug = request.slug();
        if (slug == null || slug.isEmpty() || slug.length() > MAX_SLUG
                || !SLUG_PATTERN.matcher(slug).matches()) {
            throw ApiException.validation();
        }
        String markdown = request.markdown() == null ? "" : request.markdown();
        if (RequestParams.charCount(markdown) > MAX_MARKDOWN) {
            throw ApiException.validation();
        }
        ArticleStatus status = ArticleStatus.fromWire(request.status());
        if (status == null) {
            throw ApiException.validation();
        }
        if (status == ArticleStatus.PUBLISHED && markdown.isBlank()) {
            throw ApiException.validation();
        }
        String excerpt;
        if (request.excerpt() == null || request.excerpt().isBlank()) {
            excerpt = ExcerptGenerator.generate(markdown, title);
        } else {
            excerpt = request.excerpt().strip();
            if (excerpt.isEmpty() || RequestParams.charCount(excerpt) > MAX_EXCERPT) {
                throw ApiException.validation();
            }
        }
        String categoryName = request.categoryName() == null ? null : request.categoryName().strip();
        if (categoryName != null) {
            if (categoryName.isEmpty()) {
                categoryName = null;
            } else if (RequestParams.charCount(categoryName) > MAX_TERM_NAME) {
                throw ApiException.validation();
            }
        }
        List<String> tagNames = validateTagNames(request.tagNames());
        return new NormalizedArticleInput(title, slug, markdown, excerpt, categoryName, tagNames, status);
    }

    private static List<String> validateTagNames(List<String> rawTags) {
        if (rawTags == null) {
            return List.of();
        }
        Set<String> deduped = new LinkedHashSet<>();
        for (String raw : rawTags) {
            if (raw == null) {
                throw ApiException.validation();
            }
            String name = raw.strip();
            if (name.isEmpty() || RequestParams.charCount(name) > MAX_TERM_NAME) {
                throw ApiException.validation();
            }
            deduped.add(name);
        }
        if (deduped.size() > MAX_TAGS) {
            throw ApiException.validation();
        }
        return List.copyOf(deduped);
    }
}
