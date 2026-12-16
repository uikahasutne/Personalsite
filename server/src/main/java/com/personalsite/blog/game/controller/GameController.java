package com.personalsite.blog.game.controller;

import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.QueryParams;
import com.personalsite.blog.game.dto.GameView;
import com.personalsite.blog.game.service.GameService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Set;

@RestController
@RequestMapping("/api/v1/games")
@Tag(name = "游戏", description = "公开游戏收藏（仅已公开，按 sortOrder 升序、createdAt 与 id 倒序）")
public class GameController {

    private static final Set<String> LIST_PARAMS = Set.of("page", "size");

    private final GameService gameService;

    public GameController(GameService gameService) {
        this.gameService = gameService;
    }

    @GetMapping
    @Operation(summary = "公开游戏列表", description = "支持 page、size；仅返回 published=true")
    public PageResponse<GameView> list(HttpServletRequest request) {
        QueryParams.rejectUnknown(request, LIST_PARAMS);
        return gameService.listPublic(request.getParameter("page"), request.getParameter("size"));
    }

    @GetMapping("/{id}")
    @Operation(summary = "公开游戏详情", description = "未公开或不存在返回 404 RESOURCE_NOT_FOUND")
    public GameView detail(@PathVariable String id, HttpServletRequest request) {
        QueryParams.rejectUnknown(request, Set.of());
        return gameService.detailPublic(id);
    }
}
