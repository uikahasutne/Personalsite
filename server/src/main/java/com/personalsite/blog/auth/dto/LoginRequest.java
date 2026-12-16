package com.personalsite.blog.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoginRequest(
        @Schema(description = "管理员用户名", maxLength = 64)
        @NotBlank @Size(max = 64) String username,
        @Schema(description = "管理员密码（BCrypt 校验，最长 72 字节）", maxLength = 72)
        @NotBlank @Size(max = 72) String password
) {
}
