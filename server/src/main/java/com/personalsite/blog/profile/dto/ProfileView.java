package com.personalsite.blog.profile.dto;

import com.personalsite.blog.settings.dto.SocialLink;
import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

@Schema(description = "个人简介单例 {intro,avatar,socials,techStack}；头像和社交为空时前台继承站点设置")
public record ProfileView(
        @Schema(description = "Markdown 简介，最多 5000 字符，默认空串") String intro,
        @Schema(description = "头像本地媒体 URL 或空串（空时继承站点设置）") String avatar,
        @com.fasterxml.jackson.annotation.JsonInclude(com.fasterxml.jackson.annotation.JsonInclude.Include.NON_EMPTY) String photo,
        @Schema(description = "社交链接，至多 10 个；为空时继承站点设置") List<SocialLink> socials,
        @Schema(description = "技术栈，至多 30 个去重短文本，每个 1-40 字符") List<String> techStack
) {
}
