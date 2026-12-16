package com.personalsite.blog.settings.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "社交链接：标签 1-40 字符，绝对 https URL ≤500 字符且不含用户信息")
public record SocialLink(
        @Schema(description = "展示标签，去空白后 1-40 字符") String label,
        @Schema(description = "绝对 https 地址，不含用户名/密码等用户信息") String url
) {
}
