package com.personalsite.blog.article.service;

import com.personalsite.blog.article.domain.Article;
import com.personalsite.blog.article.dto.AdminArticleDetail;
import com.personalsite.blog.article.dto.AdminArticleSummary;
import com.personalsite.blog.article.dto.ArticleDetail;
import com.personalsite.blog.article.dto.ArticleLink;
import com.personalsite.blog.article.dto.ArticleSummary;
import com.personalsite.blog.article.mapper.ArticleMapper;
import com.personalsite.blog.taxonomy.domain.Category;
import com.personalsite.blog.taxonomy.dto.Term;
import com.personalsite.blog.taxonomy.mapper.CategoryMapper;
import com.personalsite.blog.taxonomy.service.TaxonomyService;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Assembles CORE response shapes from database rows. Categories and tags are batch-loaded so a
 * page of articles never triggers per-article taxonomy queries.
 */
@Component
public class ArticleAssembler {

    private static final int RELATED_LIMIT = 4;

    private final ArticleMapper articleMapper;
    private final CategoryMapper categoryMapper;
    private final TaxonomyService taxonomyService;

    public ArticleAssembler(ArticleMapper articleMapper, CategoryMapper categoryMapper,
                            TaxonomyService taxonomyService) {
        this.articleMapper = articleMapper;
        this.categoryMapper = categoryMapper;
        this.taxonomyService = taxonomyService;
    }

    public List<ArticleSummary> toSummaries(List<Article> articles) {
        if (articles == null || articles.isEmpty()) {
            return List.of();
        }
        Set<Long> articleIds = new LinkedHashSet<>();
        Set<Long> categoryIds = new LinkedHashSet<>();
        for (Article article : articles) {
            articleIds.add(article.getId());
            if (article.getCategoryId() != null) {
                categoryIds.add(article.getCategoryId());
            }
        }
        Map<Long, Term> categories = loadCategories(categoryIds);
        Map<Long, List<Term>> tags = taxonomyService.findTagsByArticleIds(articleIds);
        List<ArticleSummary> summaries = new ArrayList<>(articles.size());
        for (Article article : articles) {
            summaries.add(toSummary(article, categories, tags));
        }
        return summaries;
    }

    public List<AdminArticleSummary> toAdminSummaries(List<Article> articles) {
        if (articles == null || articles.isEmpty()) {
            return List.of();
        }
        List<ArticleSummary> summaries = toSummaries(articles);
        List<AdminArticleSummary> result = new ArrayList<>(articles.size());
        for (int i = 0; i < articles.size(); i++) {
            result.add(fromSummary(summaries.get(i), articles.get(i)));
        }
        return result;
    }

    public AdminArticleDetail toAdminDetail(Article article) {
        ArticleSummary summary = toSummaries(List.of(article)).get(0);
        return new AdminArticleDetail(
                summary.id(), summary.slug(), summary.title(), summary.contentType(), summary.coverUrl(), summary.excerpt(), summary.category(),
                summary.tags(), summary.publishedAt(), summary.updatedAt(), summary.viewCount(),
                article.getMarkdown(), article.getStatus());
    }

    public ArticleDetail toDetail(Article article) {
        ArticleSummary summary = toSummaries(List.of(article)).get(0);
        Article older = articleMapper.selectOlderPublished(article.getPublishedAt(), article.getId());
        Article newer = articleMapper.selectNewerPublished(article.getPublishedAt(), article.getId());
        ArticleLink previous = older == null ? null : new ArticleLink(older.getSlug(), older.getTitle());
        ArticleLink next = newer == null ? null : new ArticleLink(newer.getSlug(), newer.getTitle());

        List<Article> relatedArticles = new ArrayList<>(collectRelated(article));
        return new ArticleDetail(
                summary.id(), summary.slug(), summary.title(), summary.contentType(), summary.coverUrl(), summary.excerpt(), summary.category(),
                summary.tags(), summary.publishedAt(), summary.updatedAt(), summary.viewCount(),
                article.getMarkdown(), previous, next, toSummaries(relatedArticles));
    }

    private List<Article> collectRelated(Article article) {
        List<Article> related = new ArrayList<>(RELATED_LIMIT);
        if (article.getPublishedAt() == null) {
            return related;
        }
        related.addAll(articleMapper.selectRelatedByTags(article.getId(), RELATED_LIMIT));
        if (related.size() < RELATED_LIMIT && article.getCategoryId() != null) {
            List<Long> excludeIds = new ArrayList<>();
            excludeIds.add(article.getId());
            for (Article item : related) {
                excludeIds.add(item.getId());
            }
            int missing = RELATED_LIMIT - related.size();
            related.addAll(articleMapper.selectRelatedByCategory(article.getCategoryId(), excludeIds, missing));
        }
        return related;
    }

    private Map<Long, Term> loadCategories(Set<Long> categoryIds) {
        Map<Long, Term> categories = new HashMap<>();
        if (categoryIds.isEmpty()) {
            return categories;
        }
        for (Category category : categoryMapper.findByIds(categoryIds)) {
            categories.put(category.getId(), new Term(String.valueOf(category.getId()), category.getName(), category.getCoverUrl()));
        }
        return categories;
    }

    private static ArticleSummary toSummary(Article article, Map<Long, Term> categories,
                                            Map<Long, List<Term>> tags) {
        Term category = article.getCategoryId() == null ? null : categories.get(article.getCategoryId());
        List<Term> articleTags = tags.getOrDefault(article.getId(), List.of());
        return new ArticleSummary(
                String.valueOf(article.getId()),
                article.getSlug(),
                article.getTitle(), article.getContentType(), article.getCoverUrl(),
                article.getExcerpt(),
                category,
                List.copyOf(articleTags),
                toInstant(article.getPublishedAt()),
                toInstant(article.getUpdatedAt()),
                article.getViewCount() == null ? 0L : article.getViewCount());
    }

    private static AdminArticleSummary fromSummary(ArticleSummary summary, Article article) {
        return new AdminArticleSummary(
                summary.id(), summary.slug(), summary.title(), summary.contentType(), summary.coverUrl(), summary.excerpt(), summary.category(),
                summary.tags(), summary.publishedAt(), summary.updatedAt(), summary.viewCount(),
                article.getStatus());
    }

    public static Instant toInstant(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }
}
