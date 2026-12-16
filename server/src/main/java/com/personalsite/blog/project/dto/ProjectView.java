package com.personalsite.blog.project.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;
import java.util.List;

@Schema(description = "项目展示条目")
public record ProjectView(
        @Schema(description = "十进制字符串 ID") String id,
        @Schema(description = "标题，必填，最多 150 字符") String title,
        @Schema(description = "封面本地媒体 URL 或空串") String cover,
        @Schema(description = "描述，最多 5000 字符") String description,
        @Schema(description = "技术栈，至多 30 个去重短文本，每个 1-40 字符") List<String> techStack,
        @Schema(description = "仓库地址，绝对 HTTPS 或空串，最多 500 字符") String repoUrl,
        @Schema(description = "演示地址，绝对 HTTPS 或空串，最多 500 字符") String demoUrl,
        @Schema(description = "项目状态：PLANNED/ACTIVE/COMPLETED/ARCHIVED") String status,
        @Schema(description = "排序值，非负整数") int sortOrder,
        @Schema(description = "是否公开") boolean published,
        @Schema(description = "创建时间（UTC ISO-8601）") Instant createdAt,
        @Schema(description = "更新时间（UTC ISO-8601）") Instant updatedAt
) {
}
