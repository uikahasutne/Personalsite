package com.personalsite.blog.settings.controller;

import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.settings.dto.SiteSettings;
import com.personalsite.blog.settings.service.SettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/settings")
@Tag(name = "站点配置", description = "访客端读取公开配置")
public class PublicSettingsController {

    private final SettingsService settingsService;

    public PublicSettingsController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping
    @Operation(summary = "读取公开配置", description = "返回与 GET /api/v1/admin/settings 相同的公开配置对象")
    public SiteSettings get(HttpServletRequest request) {
        rejectUnknownParams(request);
        return settingsService.get();
    }

    private static void rejectUnknownParams(HttpServletRequest request) {
        if (!request.getParameterMap().isEmpty()) {
            throw ApiException.validation();
        }
    }
}
