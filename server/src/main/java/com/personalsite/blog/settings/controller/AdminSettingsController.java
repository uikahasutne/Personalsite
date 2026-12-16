package com.personalsite.blog.settings.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.settings.dto.SiteSettings;
import com.personalsite.blog.settings.service.SettingsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/settings")
@Tag(name = "管理配置", description = "管理员读取与保存完整站点配置（需 ADMIN Bearer 令牌）")
@SecurityRequirement(name = "bearerAuth")
public class AdminSettingsController {

    private final SettingsService settingsService;

    public AdminSettingsController(SettingsService settingsService) {
        this.settingsService = settingsService;
    }

    @GetMapping
    @Operation(summary = "管理端读取配置", description = "返回与公开 GET /api/v1/settings 相同的配置对象")
    public SiteSettings get(HttpServletRequest request) {
        rejectUnknownParams(request);
        return settingsService.get();
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "保存完整配置", description = "提交完整对象（含当前 revision）；事务比较 revision，过期返回 409 SETTINGS_CONFLICT；成功返回 revision 加一后的对象")
    public SiteSettings update(
            @io.swagger.v3.oas.annotations.parameters.RequestBody(
                    required = true,
                    description = "完整配置对象（含当前 revision，拒绝未知字段与越界值）",
                    content = @Content(mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = SiteSettings.class)))
            @RequestBody JsonNode body,
            HttpServletRequest request) {
        rejectUnknownParams(request);
        return settingsService.save(body);
    }

    private static void rejectUnknownParams(HttpServletRequest request) {
        if (!request.getParameterMap().isEmpty()) {
            throw ApiException.validation();
        }
    }
}
