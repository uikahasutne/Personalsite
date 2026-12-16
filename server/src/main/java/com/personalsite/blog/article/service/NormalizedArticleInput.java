package com.personalsite.blog.article.service;

import com.personalsite.blog.article.domain.ArticleStatus;

import java.util.List;

/**
 * Validated article edit input. Names are trimmed, tags deduplicated and excerpt resolved
 * (generated when the caller left it empty).
 */
public record NormalizedArticleInput(
        String title,
        String slug,
        String markdown,
        String excerpt,
        String categoryName,
        List<String> tagNames,
        ArticleStatus status
) {
}
