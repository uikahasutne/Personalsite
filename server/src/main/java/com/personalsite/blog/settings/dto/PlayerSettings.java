package com.personalsite.blog.settings.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "全局播放器配置（不自动播放）")
public record PlayerSettings(
        @Schema(description = "是否启用播放器") boolean enabled,
        @Schema(description = "音量，整数 0-100") int volume
) {
}
