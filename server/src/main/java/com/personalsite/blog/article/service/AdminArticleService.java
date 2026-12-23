package com.personalsite.blog.article.service;

import com.personalsite.blog.article.domain.Article;
import com.personalsite.blog.article.domain.ArticleStatus;
import com.personalsite.blog.article.dto.AdminArticleDetail;
import com.personalsite.blog.article.dto.AdminArticleSummary;
import com.personalsite.blog.article.dto.ArticleEditRequest;
import com.personalsite.blog.article.mapper.ArticleMapper;
import com.personalsite.blog.article.mapper.ArticleTagMapper;
import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.article.domain.ContentType;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.RequestParams;
import com.personalsite.blog.media.service.MediaReferenceGuard;
import com.personalsite.blog.media.service.MediaUrls;
import com.personalsite.blog.taxonomy.service.TaxonomyService;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class AdminArticleService {

    private final ArticleRevisions revisions;
    private final ArticleMapper articleMapper;
    private final ArticleTagMapper articleTagMapper;
    private final TaxonomyService taxonomyService;
    private final ArticleAssembler articleAssembler;
    private final MediaReferenceGuard mediaReferenceGuard;

    public AdminArticleService(ArticleMapper articleMapper, ArticleTagMapper articleTagMapper,
                               TaxonomyService taxonomyService, ArticleAssembler articleAssembler,
                               MediaReferenceGuard mediaReferenceGuard, ArticleRevisions revisions) {
        this.revisions = revisions;
        this.articleMapper = articleMapper;
        this.articleTagMapper = articleTagMapper;
        this.taxonomyService = taxonomyService;
        this.articleAssembler = articleAssembler;
        this.mediaReferenceGuard = mediaReferenceGuard;
    }

    @Transactional(readOnly = true)
    public PageResponse<AdminArticleSummary> list(String pageRaw, String sizeRaw, String qRaw,
                                                  String statusRaw, String contentType) {
        ContentType.validate(contentType);
        int page = RequestParams.page(pageRaw);
        int size = RequestParams.size(sizeRaw);
        ArticleSearchQuery search = ArticleSearchQuery.of(qRaw);
        String status = normalizeStatusFilter(statusRaw);
        boolean useFulltext = search.isUseFulltext();
        long total = articleMapper.countAdminPage(
                search.isActive(), useFulltext, search.getText(), search.getLikePattern(), contentType, status);
        if (search.isActive() && useFulltext && total == 0) {
            // ngram cannot cover single/stopword/symbol-only queries: fall back to literal only.
            useFulltext = false;
            total = articleMapper.countAdminPage(
                    true, false, search.getText(), search.getLikePattern(), contentType, status);
        }
        List<Article> rows = total == 0
                ? List.of()
                : articleMapper.selectAdminPage(
                        search.isActive(), useFulltext, search.getText(), search.getLikePattern(),
                        contentType, status, size, (long) (page - 1) * size);
        return new PageResponse<>(articleAssembler.toAdminSummaries(rows), page, size, total);
    }

    /**
     * Deletes a DRAFT article only. Published articles are rejected with 409 ARTICLE_PUBLISHED
     * (the row is locked first so a concurrent withdraw/publish is serialized). Relations in
     * article_tag are removed in the same transaction; media and taxonomy terms are never
     * cleaned up here. Missing/invalid ids map to 404 ARTICLE_NOT_FOUND / 400 VALIDATION_ERROR.
     */
    @Transactional
    public void delete(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        Article existing = articleMapper.selectArticleByIdForUpdate(id);
        if (existing == null) {
            throw ApiException.articleNotFound();
        }
        if (!ArticleStatus.DRAFT.name().equals(existing.getStatus())) {
            throw ApiException.articlePublished();
        }
        revisions.save(articleAssembler.toAdminDetail(existing), true);
        articleTagMapper.deleteByArticleId(id);
        int deleted = articleMapper.deleteDraftArticleById(id);
        if (deleted != 1) {
            if (articleMapper.selectArticleById(id) == null) {
                throw ApiException.articleNotFound();
            }
            throw ApiException.articlePublished();
        }
    }

    @Transactional(readOnly = true)
    public AdminArticleDetail detail(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        Article article = articleMapper.selectArticleById(id);
        if (article == null) {
            throw ApiException.articleNotFound();
        }
        return articleAssembler.toAdminDetail(article);
    }

    /**
     * Creates an article together with its category/tag resolution and relations in one
     * transaction. A slug conflict rolls back any freshly created category/tag as well.
     */
    @Transactional
    public AdminArticleDetail create(ArticleEditRequest request) {
        NormalizedArticleInput input = ArticleInputValidator.validate(request);
        // Lock and verify referenced media rows in the shared lock order before writing, so a
        // concurrent media delete is either observed (409) or makes this write fail cleanly.
        validateMedia(input, request.coverUrl());
        LocalDateTime now = nowUtc();
        String contentType = request.contentType() == null ? "ARTICLE" : ContentType.validate(request.contentType());
        Long categoryId = taxonomyService.resolveCategoryId(input.categoryName(), contentType, now);
        List<Long> tagIds = taxonomyService.resolveTagIds(input.tagNames(), now);

        Article article = new Article();
        article.setSlug(input.slug());
        article.setTitle(input.title());
        article.setExcerpt(input.excerpt());
        article.setMarkdown(input.markdown());
        article.setStatus(input.status().name());
        article.setContentType(contentType);
        if (request.coverUrl() != null) article.setCoverUrl(request.coverUrl());
        article.setCategoryId(categoryId);
        article.setPublishedAt(input.status() == ArticleStatus.PUBLISHED ? now : null);
        article.setViewCount(0L);
        article.setCreatedAt(now);
        article.setUpdatedAt(now);
        try {
            articleMapper.insertArticle(article);
        } catch (DuplicateKeyException ex) {
            throw ApiException.slugConflict();
        }

        if (!tagIds.isEmpty()) {
            articleTagMapper.insertBatch(article.getId(), tagIds);
        }
        return articleAssembler.toAdminDetail(article);
    }

    /**
     * Complete replacement of an article. Editing a published article keeps its original
     * publish time; withdrawing clears it; republishing starts a new publish time.
     * Article row, category/tag resolution and article_tag rows share one transaction, so a
     * duplicate slug or any later failure rolls the whole replacement back.
     */
    @Transactional
    public AdminArticleDetail update(String idRaw, ArticleEditRequest request) {
        Long id = RequestParams.requiredId(idRaw);
        NormalizedArticleInput input = ArticleInputValidator.validate(request);
        Article existing = articleMapper.selectArticleByIdForUpdate(id);
        if (existing == null) {
            throw ApiException.articleNotFound();
        }
        validateMedia(input, request.coverUrl());
        LocalDateTime now = nowUtc();
        String contentType = request.contentType() == null ? existing.getContentType() : ContentType.validate(request.contentType());
        Long categoryId = taxonomyService.resolveCategoryId(input.categoryName(), contentType, now);
        List<Long> tagIds = taxonomyService.resolveTagIds(input.tagNames(), now);

        LocalDateTime publishedAt;
        if (input.status() == ArticleStatus.PUBLISHED) {
            publishedAt = existing.getPublishedAt() != null ? existing.getPublishedAt() : now;
        } else {
            publishedAt = null;
        }
        revisions.save(articleAssembler.toAdminDetail(existing), false);
        existing.setSlug(input.slug());
        existing.setTitle(input.title());
        existing.setExcerpt(input.excerpt());
        existing.setMarkdown(input.markdown());
        existing.setStatus(input.status().name());
        existing.setContentType(contentType);
        if (request.coverUrl() != null) existing.setCoverUrl(request.coverUrl());
        existing.setCategoryId(categoryId);
        existing.setPublishedAt(publishedAt);
        existing.setUpdatedAt(now);
        try {
            int updated = articleMapper.updateArticle(existing);
            if (updated != 1) {
                throw ApiException.articleNotFound();
            }
        } catch (DuplicateKeyException ex) {
            throw ApiException.slugConflict();
        }
        // Note: an article deleted concurrently after the read above matches 0 rows and maps to
        // 404 ARTICLE_NOT_FOUND; article rows are never recreated by an update.

        articleTagMapper.deleteByArticleId(id);
        if (!tagIds.isEmpty()) {
            articleTagMapper.insertBatch(id, tagIds);
        }
        return articleAssembler.toAdminDetail(existing);
    }

    private static String normalizeStatusFilter(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.strip();
        ArticleStatus status = ArticleStatus.fromWire(value);
        if (status == null) {
            throw ApiException.validation();
        }
        return status.name();
    }

    private static LocalDateTime nowUtc() {
        return LocalDateTime.now(Clock.systemUTC()).truncatedTo(ChronoUnit.MILLIS);
    }
    private void validateMedia(NormalizedArticleInput input, String cover) {
        if (cover != null && !cover.isEmpty() && MediaUrls.keyFromExactUrl(cover) == null) {
            throw ApiException.validation();
        }
        mediaReferenceGuard.lockAndRequireExisting(
                MediaUrls.extractKeys(input.title(), input.excerpt(), input.markdown(), cover));
    }
}
