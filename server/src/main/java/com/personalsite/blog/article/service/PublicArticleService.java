package com.personalsite.blog.article.service;

import com.personalsite.blog.article.domain.Article;
import com.personalsite.blog.article.dto.ArchiveEntry;
import com.personalsite.blog.article.dto.ArticleDetail;
import com.personalsite.blog.article.dto.ArticleSummary;
import com.personalsite.blog.article.dto.ViewCountResponse;
import com.personalsite.blog.article.mapper.ArticleMapper;
import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.RequestParams;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.util.List;
import java.util.regex.Pattern;

@Service
public class PublicArticleService {

    private static final Pattern MONTH_PATTERN = Pattern.compile("^\\d{4}-(0[1-9]|1[0-2])$");
    private static final ZoneOffset SHANGHAI_OFFSET = ZoneOffset.ofHours(8);

    private final ArticleMapper articleMapper;
    private final ArticleAssembler articleAssembler;

    public PublicArticleService(ArticleMapper articleMapper, ArticleAssembler articleAssembler) {
        this.articleMapper = articleMapper;
        this.articleAssembler = articleAssembler;
    }

    @Transactional(readOnly = true)
    public PageResponse<ArticleSummary> list(String pageRaw, String sizeRaw, String qRaw,
                                             String categoryIdRaw, String tagIdRaw, String monthRaw) {
        int page = RequestParams.page(pageRaw);
        int size = RequestParams.size(sizeRaw);
        ArticleSearchQuery search = ArticleSearchQuery.of(qRaw);
        Long categoryId = RequestParams.optionalId(categoryIdRaw);
        Long tagId = RequestParams.optionalId(tagIdRaw);
        LocalDateTime[] monthRange = parseMonthRange(monthRaw);
        LocalDateTime publishedFrom = monthRange[0];
        LocalDateTime publishedTo = monthRange[1];

        boolean useFulltext = search.isUseFulltext();
        long total = articleMapper.countPublishedPage(
                search.isActive(), useFulltext, search.getText(), search.getLikePattern(),
                categoryId, tagId, publishedFrom, publishedTo);
        if (search.isActive() && useFulltext && total == 0) {
            // ngram cannot cover single/stopword/symbol-only queries: fall back to literal only.
            useFulltext = false;
            total = articleMapper.countPublishedPage(
                    true, false, search.getText(), search.getLikePattern(),
                    categoryId, tagId, publishedFrom, publishedTo);
        }
        List<Article> rows = total == 0
                ? List.of()
                : articleMapper.selectPublishedPage(
                        search.isActive(), useFulltext, search.getText(), search.getLikePattern(),
                        categoryId, tagId, publishedFrom, publishedTo, size, (long) (page - 1) * size);
        return new PageResponse<>(articleAssembler.toSummaries(rows), page, size, total);
    }

    @Transactional(readOnly = true)
    public ArticleDetail detail(String slug) {
        Article article = articleMapper.selectPublishedBySlug(slug);
        if (article == null) {
            throw ApiException.articleNotFound();
        }
        return articleAssembler.toDetail(article);
    }

    /**
     * Atomically increments the published article view count and returns the new value.
     * Draft or unknown slugs are indistinguishable from missing articles (404 ARTICLE_NOT_FOUND).
     */
    @Transactional
    public ViewCountResponse incrementViews(String slug) {
        int updated = articleMapper.incrementPublishedViewCount(slug);
        if (updated == 0) {
            throw ApiException.articleNotFound();
        }
        Long viewCount = articleMapper.selectPublishedViewCount(slug);
        return new ViewCountResponse(viewCount == null ? 0L : viewCount);
    }

    @Transactional(readOnly = true)
    public List<ArchiveEntry> archives() {
        return articleMapper.selectArchives().stream()
                .map(row -> new ArchiveEntry(row.getArchiveMonth(), row.getArticleCount()))
                .toList();
    }

    private static LocalDateTime[] parseMonthRange(String raw) {
        if (raw == null || raw.isBlank()) {
            return new LocalDateTime[]{null, null};
        }
        String month = raw.strip();
        if (!MONTH_PATTERN.matcher(month).matches()) {
            throw ApiException.validation();
        }
        YearMonth yearMonth;
        try {
            yearMonth = YearMonth.parse(month);
        } catch (RuntimeException ex) {
            throw ApiException.validation();
        }
        LocalDateTime from = yearMonth.atDay(1).atStartOfDay()
                .atOffset(SHANGHAI_OFFSET)
                .withOffsetSameInstant(ZoneOffset.UTC)
                .toLocalDateTime();
        LocalDateTime to = yearMonth.plusMonths(1).atDay(1).atStartOfDay()
                .atOffset(SHANGHAI_OFFSET)
                .withOffsetSameInstant(ZoneOffset.UTC)
                .toLocalDateTime();
        return new LocalDateTime[]{from, to};
    }
}
