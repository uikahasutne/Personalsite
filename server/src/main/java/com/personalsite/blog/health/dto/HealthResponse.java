package com.personalsite.blog.health.dto;

import io.swagger.v3.oas.annotations.media.Schema;

public record HealthResponse(
        @Schema(description = "服务状态", example = "UP")
        String status
) {
}
