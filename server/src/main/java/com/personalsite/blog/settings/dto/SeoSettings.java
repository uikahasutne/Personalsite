package com.personalsite.blog.settings.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "站点 SEO 文本")
public record SeoSettings(
        @Schema(description = "SEO 标题，最多 100 字符") String title,
        @Schema(description = "SEO 描述，最多 300 字符") String description
) {
}
