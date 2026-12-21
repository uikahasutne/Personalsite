package com.personalsite.blog.settings.dto;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;
import java.util.Map;

/**
 * BACKOFFICE settings object. GET /settings and GET /admin/settings return the same object;
 * PUT /admin/settings submits the complete object including the current revision and returns
 * the same shape with revision incremented by one.
 */
@Schema(description = "站点配置对象（含乐观锁 revision，初始为 0）")
public record SiteSettings(
        @Schema(description = "配置版本，保存成功时加一") long revision,
        @Schema(description = "站点名称，去空白后 1-40 字符") String name,
        @Schema(description = "Logo 本地媒体 URL 或空串") String logo,
        @Schema(description = "头像本地媒体 URL 或空串") String avatar,
        @Schema(description = "签名，最多 200 字符") String signature,
        @Schema(description = "各页面背景，键限导航可选值与 articleDetail，值为空串或存在的本地媒体 URL")
        Map<String, String> backgrounds,
        @Schema(description = "主题色，#RRGGBB") String accent,
        @Schema(description = "字体：system、serif 或 sans") String font,
        @Schema(description = "玻璃透明度，整数 40-100") int opacity,
        @Schema(description = "背景模糊，整数 0-32") int blur,
        @Schema(description = "是否启用动效") boolean motion,
        @Schema(description = "是否启用粒子效果") boolean particles,
        @Schema(description = "导航项顺序，不允许重复且必须包含 home") List<String> navigation,
        @Schema(description = "首页模块顺序，不允许重复") List<String> modules,
        @Schema(description = "社交链接，至多 10 个") List<SocialLink> socials,
        @Schema(description = "页脚文本，最多 200 字符") String footer,
        @Schema(description = "播放器配置") PlayerSettings player,
        @Schema(description = "SEO 配置") SeoSettings seo,
        @Schema(description = "公告文本，最多 500 字符") String announcement,
        com.fasterxml.jackson.databind.JsonNode studio
) {
}
