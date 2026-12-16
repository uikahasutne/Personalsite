package com.personalsite.blog.article.controller;

import com.personalsite.blog.article.dto.ArchiveEntry;
import com.personalsite.blog.article.service.PublicArticleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/v1/archives")
@Tag(name = "归档", description = "按 Asia/Shanghai 月份统计已发布文章")
public class ArchiveController {

    private final PublicArticleService publicArticleService;

    public ArchiveController(PublicArticleService publicArticleService) {
        this.publicArticleService = publicArticleService;
    }

    @GetMapping
    @Operation(summary = "归档列表", description = "返回 [{month, articleCount}]，月份降序，仅统计已发布文章")
    public List<ArchiveEntry> archives() {
        return publicArticleService.archives();
    }
}
