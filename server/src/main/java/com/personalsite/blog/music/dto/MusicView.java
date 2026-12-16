package com.personalsite.blog.music.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

@Schema(description = "音乐收藏条目；合法音源 audioUrl 与外链 externalUrl 至少一个非空")
public record MusicView(
        @Schema(description = "十进制字符串 ID") String id,
        @Schema(description = "曲名，必填，最多 150 字符") String title,
        @Schema(description = "艺人，必填，最多 150 字符") String artist,
        @Schema(description = "专辑，最多 150 字符，可为空串") String album,
        @Schema(description = "封面本地媒体 URL 或空串") String cover,
        @Schema(description = "合法音源：绝对 HTTPS 地址（无内嵌凭据，≤500）或空串") String audioUrl,
        @Schema(description = "外链：绝对 HTTPS 地址（无内嵌凭据，≤500）或空串") String externalUrl,
        @Schema(description = "排序值，非负整数") int sortOrder,
        @Schema(description = "是否公开") boolean published,
        @Schema(description = "创建时间（UTC ISO-8601）") Instant createdAt,
        @Schema(description = "更新时间（UTC ISO-8601）") Instant updatedAt
) {
}
