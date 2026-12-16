package com.personalsite.blog.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.Instant;

public record LoginResponse(
        @Schema(description = "Bearer 访问令牌（仅保存在内存中）")
        String accessToken,
        @Schema(description = "过期时间（ISO-8601 UTC）")
        Instant expiresAt,
        @Schema(description = "管理员用户名")
        String username
) {
}
