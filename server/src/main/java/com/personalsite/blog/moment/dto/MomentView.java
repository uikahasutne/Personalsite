package com.personalsite.blog.moment.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(description = "动态：纯文本与本地图片（至少一项非空），publishedAt 由服务端维护")
public record MomentView(
        @Schema(description = "十进制字符串 ID") String id,
        @Schema(description = "Markdown 正文，最多 5000 字符，可为空串") String text,
        @Schema(description = "生活栏目 timeline、screen 或 trips") String channel,
        @Schema(description = "本地图片 URL 数组，至多 12 项") List<String> images,
        @Schema(description = "排序值，非负整数") int sortOrder,
        @Schema(description = "是否公开，默认 false") boolean published,
        @Schema(description = "首次公开时间（UTC ISO-8601），从未公开为 null") Instant publishedAt,
        @Schema(description = "创建时间（UTC ISO-8601）") Instant createdAt,
        @Schema(description = "更新时间（UTC ISO-8601）") Instant updatedAt
) {
}
