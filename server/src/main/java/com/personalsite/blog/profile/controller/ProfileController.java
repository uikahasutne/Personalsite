package com.personalsite.blog.profile.controller;

import com.personalsite.blog.common.web.QueryParams;
import com.personalsite.blog.profile.dto.ProfileView;
import com.personalsite.blog.profile.service.ProfileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

@RestController
@RequestMapping("/api/v1/profile")
@Tag(name = "个人简介", description = "公开读取个人简介单例 {intro,avatar,socials,techStack}，默认空值")
public class ProfileController {

    private final ProfileService profileService;

    public ProfileController(ProfileService profileService) {
        this.profileService = profileService;
    }

    @GetMapping
    @Operation(summary = "读取个人简介", description = "返回 {intro,avatar,socials,techStack}；空头像与空社交由前台继承站点设置")
    public ProfileView get(HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return profileService.get();
    }
}
