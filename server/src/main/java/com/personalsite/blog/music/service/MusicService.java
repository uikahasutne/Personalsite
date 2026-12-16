package com.personalsite.blog.music.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.common.web.JsonFields;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.RequestParams;
import com.personalsite.blog.media.service.MediaReferenceGuard;
import com.personalsite.blog.music.domain.Music;
import com.personalsite.blog.music.dto.MusicView;
import com.personalsite.blog.music.mapper.MusicMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;

@Service
public class MusicService {

    public static final int MAX_TITLE = 150;
    public static final int MAX_ARTIST = 150;
    public static final int MAX_ALBUM = 150;

    private static final Set<String> ALLOWED = JsonFields.fields(
            "title", "artist", "album", "cover", "audioUrl", "externalUrl", "sortOrder", "published");

    private final MusicMapper musicMapper;
    private final MediaReferenceGuard mediaReferenceGuard;

    public MusicService(MusicMapper musicMapper, MediaReferenceGuard mediaReferenceGuard) {
        this.musicMapper = musicMapper;
        this.mediaReferenceGuard = mediaReferenceGuard;
    }

    @Transactional(readOnly = true)
    public PageResponse<MusicView> listPublic(String pageRaw, String sizeRaw) {
        int page = RequestParams.page(pageRaw);
        int size = RequestParams.size(sizeRaw);
        long total = musicMapper.countPublished();
        List<MusicView> items = total == 0 ? List.of()
                : musicMapper.selectPublishedPage(size, (long) (page - 1) * size).stream().map(MusicService::toView).toList();
        return new PageResponse<>(items, page, size, total);
    }

    @Transactional(readOnly = true)
    public MusicView detailPublic(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        Music music = musicMapper.selectPublishedById(id);
        if (music == null) {
            throw ApiException.resourceNotFound();
        }
        return toView(music);
    }

    @Transactional(readOnly = true)
    public PageResponse<MusicView> listAdmin(String pageRaw, String sizeRaw) {
        int page = RequestParams.page(pageRaw);
        int size = RequestParams.size(sizeRaw);
        long total = musicMapper.countAdmin();
        List<MusicView> items = total == 0 ? List.of()
                : musicMapper.selectAdminPage(size, (long) (page - 1) * size).stream().map(MusicService::toView).toList();
        return new PageResponse<>(items, page, size, total);
    }

    @Transactional(readOnly = true)
    public MusicView detailAdmin(String idRaw) {
        return toView(requireExisting(RequestParams.requiredId(idRaw)));
    }

    @Transactional
    public MusicView create(JsonNode body) {
        ValidatedMusic input = validate(body);
        mediaReferenceGuard.lockAndRequireExisting(input.mediaKeys());
        LocalDateTime now = MomentTimes.nowUtc();
        Music music = new Music();
        apply(music, input);
        music.setCreatedAt(now);
        music.setUpdatedAt(now);
        musicMapper.insertMusic(music);
        if (music.getId() == null) {
            throw new IllegalStateException("Music insert returned no id");
        }
        return toView(music);
    }

    @Transactional
    public MusicView update(String idRaw, JsonNode body) {
        Long id = RequestParams.requiredId(idRaw);
        ValidatedMusic input = validate(body);
        Music existing = requireExisting(id);
        mediaReferenceGuard.lockAndRequireExisting(input.mediaKeys());
        apply(existing, input);
        existing.setUpdatedAt(MomentTimes.nowUtc());
        if (musicMapper.updateMusic(existing) != 1) {
            throw ApiException.resourceNotFound();
        }
        return toView(existing);
    }

    @Transactional
    public void delete(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        requireExisting(id);
        if (musicMapper.deleteMusicById(id) != 1) {
            throw ApiException.resourceNotFound();
        }
    }

    private Music requireExisting(Long id) {
        Music music = musicMapper.selectMusicById(id);
        if (music == null) {
            throw ApiException.resourceNotFound();
        }
        return music;
    }

    private static void apply(Music music, ValidatedMusic input) {
        music.setTitle(input.title());
        music.setArtist(input.artist());
        music.setAlbum(input.album());
        music.setCover(input.cover());
        music.setAudioUrl(input.audioUrl());
        music.setExternalUrl(input.externalUrl());
        music.setSortOrder(input.sortOrder());
        music.setPublished(input.published());
    }

    record ValidatedMusic(String title, String artist, String album, String cover, String audioUrl,
                          String externalUrl, int sortOrder, boolean published, Set<String> mediaKeys) {
    }

    static ValidatedMusic validate(JsonNode body) {
        JsonFields.requireObject(body);
        for (String name : iterableNames(body)) {
            if (!ALLOWED.contains(name)) {
                throw ApiException.validation();
            }
        }
        String title = JsonFields.requireTrimmed(body, "title", MAX_TITLE);
        String artist = JsonFields.requireTrimmed(body, "artist", MAX_ARTIST);
        String album = body.has("album") ? JsonFields.optionalTrimmed(body, "album", MAX_ALBUM) : "";
        Set<String> mediaKeys = new java.util.LinkedHashSet<>();
        String cover = body.has("cover") ? JsonFields.optionalMedia(body, "cover", mediaKeys) : "";
        String audioUrl = body.has("audioUrl") ? JsonFields.optionalHttpsUrl(body, "audioUrl") : "";
        String externalUrl = body.has("externalUrl") ? JsonFields.optionalHttpsUrl(body, "externalUrl") : "";
        if (audioUrl.isEmpty() && externalUrl.isEmpty()) {
            throw ApiException.validation();
        }
        JsonFields.SortPublish sp = JsonFields.sortAndPublish(body, 0, false);
        return new ValidatedMusic(title, artist, album, cover, audioUrl, externalUrl, sp.sortOrder(), sp.published(),
                Set.copyOf(mediaKeys));
    }

    private static Iterable<String> iterableNames(JsonNode body) {
        List<String> names = new java.util.ArrayList<>();
        body.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private static MusicView toView(Music m) {
        return new MusicView(String.valueOf(m.getId()), m.getTitle(), m.getArtist(),
                m.getAlbum() == null ? "" : m.getAlbum(), m.getCover() == null ? "" : m.getCover(),
                m.getAudioUrl() == null ? "" : m.getAudioUrl(), m.getExternalUrl() == null ? "" : m.getExternalUrl(),
                m.getSortOrder(), m.isPublished(), MomentTimes.toInstant(m.getCreatedAt()),
                MomentTimes.toInstant(m.getUpdatedAt()));
    }
}
