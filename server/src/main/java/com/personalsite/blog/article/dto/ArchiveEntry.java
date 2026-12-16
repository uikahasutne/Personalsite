package com.personalsite.blog.article.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "按 Asia/Shanghai 月份归档的文章数量")
public record ArchiveEntry(
        @Schema(description = "月份，格式 YYYY-MM") String month,
        @Schema(description = "已发布文章数量") long articleCount
) {
}
