package com.personalsite.blog.health.controller;

import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.health.dto.HealthResponse;
import com.personalsite.blog.health.service.HealthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@Tag(name = "健康检查", description = "服务与数据库存活探针")
public class HealthController {

    private final HealthService healthService;

    public HealthController(HealthService healthService) {
        this.healthService = healthService;
    }

    @GetMapping("/health")
    @Operation(summary = "健康检查", description = "对真实数据库执行 SELECT 1 探活；失败返回 503 SERVICE_UNAVAILABLE")
    public HealthResponse health() {
        if (!healthService.isDatabaseUp()) {
            throw ApiException.serviceUnavailable();
        }
        return new HealthResponse("UP");
    }
}
