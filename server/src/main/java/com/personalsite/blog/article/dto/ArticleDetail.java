package com.personalsite.blog.article.dto;

import com.personalsite.blog.taxonomy.dto.Term;
import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(description = "文章详情")
public record ArticleDetail(
        @Schema(description = "十进制字符串 ID") String id,
        @Schema(description = "文章 slug") String slug,
        @Schema(description = "标题") String title,
        String contentType,
        String coverUrl,
        @Schema(description = "纯文本摘要") String excerpt,
        @Schema(description = "分类，可为 null") Term category,
        @Schema(description = "标签列表") List<Term> tags,
        @Schema(description = "发布时间（UTC ISO-8601）") Instant publishedAt,
        @Schema(description = "更新时间（UTC ISO-8601）") Instant updatedAt,
        @Schema(description = "访问量") long viewCount,
        @Schema(description = "原始 Markdown") String markdown,
        @Schema(description = "较旧的一篇，可为 null") ArticleLink previous,
        @Schema(description = "较新的一篇，可为 null") ArticleLink next,
        @Schema(description = "相关文章，至多四项，优先同标签再同分类") List<ArticleSummary> related
) {
}
