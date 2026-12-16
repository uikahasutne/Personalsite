package com.personalsite.blog.game.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.common.web.JsonFields;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.RequestParams;
import com.personalsite.blog.game.domain.Game;
import com.personalsite.blog.game.dto.GameView;
import com.personalsite.blog.game.mapper.GameMapper;
import com.personalsite.blog.media.service.MediaReferenceGuard;
import com.personalsite.blog.music.service.MomentTimes;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
public class GameService {

    public static final int MAX_TITLE = 150;
    public static final int MAX_TEXT = 5000;
    public static final Set<String> PLAY_STATUSES = Set.of("WISHLIST", "PLAYING", "COMPLETED", "PAUSED", "DROPPED");
    private static final Set<String> ALLOWED = JsonFields.fields(
            "title", "cover", "description", "playStatus", "rating", "hours", "review", "steamAppId",
            "sortOrder", "published");

    private final GameMapper gameMapper;
    private final MediaReferenceGuard mediaReferenceGuard;

    public GameService(GameMapper gameMapper, MediaReferenceGuard mediaReferenceGuard) {
        this.gameMapper = gameMapper;
        this.mediaReferenceGuard = mediaReferenceGuard;
    }

    @Transactional(readOnly = true)
    public PageResponse<GameView> listPublic(String pageRaw, String sizeRaw) {
        int page = RequestParams.page(pageRaw);
        int size = RequestParams.size(sizeRaw);
        long total = gameMapper.countPublished();
        List<GameView> items = total == 0 ? List.of()
                : gameMapper.selectPublishedPage(size, (long) (page - 1) * size).stream().map(GameService::toView).toList();
        return new PageResponse<>(items, page, size, total);
    }

    @Transactional(readOnly = true)
    public GameView detailPublic(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        Game game = gameMapper.selectPublishedById(id);
        if (game == null) {
            throw ApiException.resourceNotFound();
        }
        return toView(game);
    }

    @Transactional(readOnly = true)
    public PageResponse<GameView> listAdmin(String pageRaw, String sizeRaw) {
        int page = RequestParams.page(pageRaw);
        int size = RequestParams.size(sizeRaw);
        long total = gameMapper.countAdmin();
        List<GameView> items = total == 0 ? List.of()
                : gameMapper.selectAdminPage(size, (long) (page - 1) * size).stream().map(GameService::toView).toList();
        return new PageResponse<>(items, page, size, total);
    }

    @Transactional(readOnly = true)
    public GameView detailAdmin(String idRaw) {
        return toView(requireExisting(RequestParams.requiredId(idRaw)));
    }

    @Transactional
    public GameView create(JsonNode body) {
        ValidatedGame input = validate(body);
        mediaReferenceGuard.lockAndRequireExisting(input.mediaKeys());
        LocalDateTime now = MomentTimes.nowUtc();
        Game game = new Game();
        apply(game, input);
        game.setCreatedAt(now);
        game.setUpdatedAt(now);
        gameMapper.insertGame(game);
        if (game.getId() == null) {
            throw new IllegalStateException("Game insert returned no id");
        }
        return toView(game);
    }

    @Transactional
    public GameView update(String idRaw, JsonNode body) {
        Long id = RequestParams.requiredId(idRaw);
        ValidatedGame input = validate(body);
        Game existing = requireExisting(id);
        mediaReferenceGuard.lockAndRequireExisting(input.mediaKeys());
        apply(existing, input);
        existing.setUpdatedAt(MomentTimes.nowUtc());
        if (gameMapper.updateGame(existing) != 1) {
            throw ApiException.resourceNotFound();
        }
        return toView(existing);
    }

    @Transactional
    public void delete(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        requireExisting(id);
        if (gameMapper.deleteGameById(id) != 1) {
            throw ApiException.resourceNotFound();
        }
    }

    private Game requireExisting(Long id) {
        Game game = gameMapper.selectGameById(id);
        if (game == null) {
            throw ApiException.resourceNotFound();
        }
        return game;
    }

    private static void apply(Game game, ValidatedGame input) {
        game.setTitle(input.title());
        game.setCover(input.cover());
        game.setDescription(input.description());
        game.setPlayStatus(input.playStatus());
        game.setRating(input.rating());
        game.setHours(input.hours());
        game.setReview(input.review());
        game.setSteamAppId(input.steamAppId());
        game.setSortOrder(input.sortOrder());
        game.setPublished(input.published());
    }

    record ValidatedGame(String title, String cover, String description, String playStatus, BigDecimal rating,
                         BigDecimal hours, String review, String steamAppId, int sortOrder, boolean published,
                         Set<String> mediaKeys) {
    }

    static ValidatedGame validate(JsonNode body) {
        JsonFields.requireObject(body);
        for (String name : iterableNames(body)) {
            if (!ALLOWED.contains(name)) {
                throw ApiException.validation();
            }
        }
        String title = JsonFields.requireTrimmed(body, "title", MAX_TITLE);
        Set<String> mediaKeys = new java.util.LinkedHashSet<>();
        String cover = body.has("cover") ? JsonFields.optionalMedia(body, "cover", mediaKeys) : "";
        String description = body.has("description") ? JsonFields.optionalTrimmed(body, "description", MAX_TEXT) : "";
        String playStatus = JsonFields.requireText(body, "playStatus");
        if (!PLAY_STATUSES.contains(playStatus)) {
            throw ApiException.validation();
        }
        String ratingRaw = JsonFields.optionalOneDecimal(body, "rating", 0, 10);
        String hoursRaw = JsonFields.requireOneDecimal(body, "hours", 0, 999999.9);
        String review = body.has("review") ? JsonFields.optionalTrimmed(body, "review", MAX_TEXT) : "";
        String steamAppId = body.has("steamAppId") ? JsonFields.nullableSteamAppId(body, "steamAppId") : null;
        JsonFields.SortPublish sp = JsonFields.sortAndPublish(body, 0, false);
        return new ValidatedGame(title, cover, description, playStatus,
                ratingRaw == null ? null : new BigDecimal(ratingRaw), new BigDecimal(hoursRaw),
                review, steamAppId, sp.sortOrder(), sp.published(), Set.copyOf(mediaKeys));
    }

    private static Iterable<String> iterableNames(JsonNode body) {
        List<String> names = new java.util.ArrayList<>();
        body.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private static GameView toView(Game g) {
        return new GameView(String.valueOf(g.getId()), g.getTitle(), g.getCover() == null ? "" : g.getCover(),
                g.getDescription() == null ? "" : g.getDescription(), g.getPlayStatus(), g.getRating(),
                g.getHours() == null ? BigDecimal.ZERO : g.getHours(),
                g.getReview() == null ? "" : g.getReview(), g.getSteamAppId(), g.getSortOrder(), g.isPublished(),
                MomentTimes.toInstant(g.getCreatedAt()), MomentTimes.toInstant(g.getUpdatedAt()));
    }
}
