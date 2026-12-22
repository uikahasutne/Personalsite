package com.personalsite.blog.taxonomy.dto;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "分类或标签")
public record Term(
        @Schema(description = "十进制字符串 ID") String id,
        @Schema(description = "名称") String name,
        @JsonInclude(JsonInclude.Include.NON_EMPTY) String coverUrl
) {
    public Term(String id, String name) { this(id, name, null); }
}
