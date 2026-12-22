package com.personalsite.blog.moment.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.common.web.JsonFields;
import com.personalsite.blog.common.web.PageResponse;
import com.personalsite.blog.common.web.RequestParams;
import com.personalsite.blog.media.service.MediaReferenceGuard;
import com.personalsite.blog.moment.domain.Moment;
import com.personalsite.blog.moment.dto.MomentView;
import com.personalsite.blog.moment.mapper.MomentMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

@Service
public class MomentService {

    public static final int MAX_TEXT = 5000;
    public static final int MAX_IMAGES = 12;

    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };

    private final MomentMapper momentMapper;
    private final MediaReferenceGuard mediaReferenceGuard;
    private final ObjectMapper objectMapper;

    public MomentService(MomentMapper momentMapper, MediaReferenceGuard mediaReferenceGuard,
                         ObjectMapper objectMapper) {
        this.momentMapper = momentMapper;
        this.mediaReferenceGuard = mediaReferenceGuard;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public PageResponse<MomentView> listPublic(String pageRaw, String sizeRaw, String channel) {
        if (channel != null) validateChannel(channel);
        int page = RequestParams.page(pageRaw);
        int size = RequestParams.size(sizeRaw);
        long total = momentMapper.countPublished(channel);
        List<MomentView> items = total == 0 ? List.of()
                : momentMapper.selectPublishedPage(channel, size, (long) (page - 1) * size).stream().map(this::toView).toList();
        return new PageResponse<>(items, page, size, total);
    }

    @Transactional(readOnly = true)
    public MomentView detailPublic(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        Moment moment = momentMapper.selectPublishedById(id);
        if (moment == null) {
            throw ApiException.resourceNotFound();
        }
        return toView(moment);
    }

    @Transactional(readOnly = true)
    public PageResponse<MomentView> listAdmin(String pageRaw, String sizeRaw) {
        int page = RequestParams.page(pageRaw);
        int size = RequestParams.size(sizeRaw);
        long total = momentMapper.countAdmin();
        List<MomentView> items = total == 0 ? List.of()
                : momentMapper.selectAdminPage(size, (long) (page - 1) * size).stream().map(this::toView).toList();
        return new PageResponse<>(items, page, size, total);
    }

    @Transactional(readOnly = true)
    public MomentView detailAdmin(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        return toView(requireExisting(id));
    }

    @Transactional
    public MomentView create(JsonNode body) {
        ValidatedMoment input = validate(body);
        mediaReferenceGuard.lockAndRequireExisting(input.mediaKeys());
        LocalDateTime now = nowUtc();
        Moment moment = new Moment();
        moment.setText(input.text());
        moment.setChannel(input.channel() == null ? "timeline" : input.channel());
        moment.setImages(writeJson(input.images()));
        moment.setSortOrder(input.sortOrder());
        moment.setPublished(input.published());
        moment.setPublishedAt(input.published() ? now : null);
        moment.setCreatedAt(now);
        moment.setUpdatedAt(now);
        momentMapper.insertMoment(moment);
        if (moment.getId() == null) {
            throw new IllegalStateException("Moment insert returned no id");
        }
        return toView(moment);
    }

    @Transactional
    public MomentView update(String idRaw, JsonNode body) {
        Long id = RequestParams.requiredId(idRaw);
        ValidatedMoment input = validate(body);
        Moment existing = requireExisting(id);
        mediaReferenceGuard.lockAndRequireExisting(input.mediaKeys());
        LocalDateTime now = nowUtc();
        existing.setText(input.text());
        if (input.channel() != null) existing.setChannel(input.channel());
        existing.setImages(writeJson(input.images()));
        existing.setSortOrder(input.sortOrder());
        existing.setPublished(input.published());
        if (input.published() && existing.getPublishedAt() == null) {
            // First time published: the timeline uses the first publish time and keeps it.
            existing.setPublishedAt(now);
        }
        existing.setUpdatedAt(now);
        if (momentMapper.updateMoment(existing) != 1) {
            throw ApiException.resourceNotFound();
        }
        return toView(existing);
    }

    @Transactional
    public void delete(String idRaw) {
        Long id = RequestParams.requiredId(idRaw);
        requireExisting(id);
        if (momentMapper.deleteMomentById(id) != 1) {
            throw ApiException.resourceNotFound();
        }
    }

    private Moment requireExisting(Long id) {
        Moment moment = momentMapper.selectMomentById(id);
        if (moment == null) {
            throw ApiException.resourceNotFound();
        }
        return moment;
    }

    private static String validateChannel(String channel) {
        if (channel == null || !Set.of("timeline", "screen", "trips").contains(channel)) {
            throw ApiException.validation();
        }
        return channel;
    }

    record ValidatedMoment(String text, String channel, List<String> images, int sortOrder, boolean published, Set<String> mediaKeys) {
    }

    static ValidatedMoment validate(JsonNode body) {
        JsonFields.requireObject(body);
        Set<String> allowed = JsonFields.fields("text", "channel", "images", "sortOrder", "published");
        for (String name : iterableFieldNames(body)) {
            if (!allowed.contains(name)) {
                throw ApiException.validation();
            }
        }
        String text = body.has("text") ? JsonFields.requireMaxText(body, "text", MAX_TEXT) : "";
        Set<String> mediaKeys = new java.util.LinkedHashSet<>();
        mediaKeys.addAll(com.personalsite.blog.media.service.MediaUrls.extractKeys(text));
        List<String> images = body.has("images")
                ? JsonFields.mediaArray(body, "images", MAX_IMAGES, mediaKeys) : List.of();
        if (text.isBlank() && images.isEmpty()) {
            throw ApiException.validation();
        }
        JsonFields.SortPublish sp = JsonFields.sortAndPublish(body, 0, false);
        return new ValidatedMoment(text, body.has("channel") ? validateChannel(body.get("channel").textValue()) : null, images, sp.sortOrder(), sp.published(), Set.copyOf(mediaKeys));
    }

    private static Iterable<String> iterableFieldNames(JsonNode body) {
        List<String> names = new java.util.ArrayList<>();
        body.fieldNames().forEachRemaining(names::add);
        return names;
    }

    private MomentView toView(Moment moment) {
        return new MomentView(
                String.valueOf(moment.getId()),
                moment.getText() == null ? "" : moment.getText(),
                moment.getChannel(), readImages(moment.getImages()),
                moment.getSortOrder(),
                moment.isPublished(),
                toInstant(moment.getPublishedAt()),
                toInstant(moment.getCreatedAt()),
                toInstant(moment.getUpdatedAt()));
    }

    private List<String> readImages(String json) {
        if (json == null || json.isBlank()) {
            return List.of();
        }
        try {
            List<String> parsed = objectMapper.readValue(json, STRING_LIST);
            return parsed == null ? List.of() : parsed;
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to deserialize moment images", ex);
        }
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize moment images", ex);
        }
    }

    static Instant toInstant(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }

    static LocalDateTime nowUtc() {
        return LocalDateTime.now(Clock.systemUTC()).truncatedTo(ChronoUnit.MILLIS);
    }
}
