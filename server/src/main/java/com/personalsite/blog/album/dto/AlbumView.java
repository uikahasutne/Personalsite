package com.personalsite.blog.album.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "相册（照片分类）")
public record AlbumView(
        @Schema(description = "十进制字符串 ID") String id,
        @Schema(description = "相册标题，必填，最多 150 字符") String title,
        @Schema(description = "描述，最多 5000 字符") String description,
        @Schema(description = "封面本地媒体 URL 或空串") String cover,
        @Schema(description = "排序值，非负整数") int sortOrder,
        @Schema(description = "是否公开；未公开时其照片不公开") boolean published,
        @Schema(description = "创建时间（UTC ISO-8601）") Instant createdAt,
        @Schema(description = "更新时间（UTC ISO-8601）") Instant updatedAt
) {
}
