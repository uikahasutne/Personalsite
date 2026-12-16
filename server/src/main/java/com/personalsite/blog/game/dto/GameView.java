package com.personalsite.blog.game.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.math.BigDecimal;
import java.time.Instant;

@Schema(description = "游戏收藏条目")
public record GameView(
        @Schema(description = "十进制字符串 ID") String id,
        @Schema(description = "标题，必填，最多 150 字符") String title,
        @Schema(description = "封面本地媒体 URL 或空串") String cover,
        @Schema(description = "简介，最多 5000 字符") String description,
        @Schema(description = "游玩状态：WISHLIST/PLAYING/COMPLETED/PAUSED/DROPPED") String playStatus,
        @Schema(description = "评分 0-10（一位小数），未评分为 null") BigDecimal rating,
        @Schema(description = "游玩时长（小时，非负一位小数）") BigDecimal hours,
        @Schema(description = "评价，最多 5000 字符") String review,
        @Schema(description = "Steam App ID（预留，可空数字字符串）") String steamAppId,
        @Schema(description = "排序值，非负整数") int sortOrder,
        @Schema(description = "是否公开") boolean published,
        @Schema(description = "创建时间（UTC ISO-8601）") Instant createdAt,
        @Schema(description = "更新时间（UTC ISO-8601）") Instant updatedAt
) {
}
