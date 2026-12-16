package com.personalsite.blog.article.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "上一篇或下一篇文章链接")
public record ArticleLink(
        @Schema(description = "文章 slug") String slug,
        @Schema(description = "文章标题") String title
) {
}
