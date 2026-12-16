package com.personalsite.blog.profile.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.common.web.QueryParams;
import com.personalsite.blog.profile.dto.ProfileView;
import com.personalsite.blog.profile.service.ProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

@RestController
@RequestMapping("/api/v1/admin/profile")
@Tag(name = "管理个人简介", description = "管理员读取与保存个人简介单例（需 ADMIN Bearer 令牌）")
@SecurityRequirement(name = "bearerAuth")
public class AdminProfileController {

    private final ProfileService profileService;

    public AdminProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    @Operation(summary = "管理端读取个人简介", description = "返回与公开 GET /api/v1/profile 相同的对象")
    public ProfileView get(HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return profileService.get();
    }

    @PutMapping(consumes = MediaType.APPLICATION_JSON_VALUE)
    @Operation(summary = "保存个人简介", description = "提交完整 {intro,avatar,socials,techStack}，拒绝未知字段；avatar 为本地媒体 URL 或空，socials 至多 10 个绝对 HTTPS 链接，techStack 至多 30 项")
    public ProfileView update(@RequestBody JsonNode body, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return profileService.save(body);
    }
}
