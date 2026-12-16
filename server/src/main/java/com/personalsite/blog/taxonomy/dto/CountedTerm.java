package com.personalsite.blog.taxonomy.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "带已发布文章数量的分类或标签")
public record CountedTerm(
        @Schema(description = "十进制字符串 ID") String id,
        @Schema(description = "名称") String name,
        @Schema(description = "已发布文章数量") long articleCount
) {
}
