package com.personalsite.blog.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record MeResponse(
        @Schema(description = "管理员用户名")
        String username,
        @Schema(description = "角色", example = "ADMIN")
        String role
) {
}
