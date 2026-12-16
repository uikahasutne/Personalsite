package com.personalsite.blog.article.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "访问计数响应")
public record ViewCountResponse(
        @Schema(description = "最新访问量") long viewCount
) {
}
