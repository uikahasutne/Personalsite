package com.personalsite.blog.settings.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.media.service.MediaReferenceGuard;
import com.personalsite.blog.settings.domain.SiteSettingEntity;
import com.personalsite.blog.settings.dto.PlayerSettings;
import com.personalsite.blog.settings.dto.SeoSettings;
import com.personalsite.blog.settings.dto.SiteSettings;
import com.personalsite.blog.settings.dto.SocialLink;
import com.personalsite.blog.settings.mapper.SiteSettingMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Reads and saves the single site settings record. Saves compare the submitted revision under a
 * row lock (409 SETTINGS_CONFLICT when stale) and lock referenced media rows in the shared lock
 * order before writing, so settings can never reference concurrently deleted media.
 */
@Service
public class SettingsService {

    private static final TypeReference<LinkedHashMap<String, String>> STRING_MAP = new TypeReference<>() {
    };
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };
    private static final TypeReference<List<SocialLink>> SOCIAL_LIST = new TypeReference<>() {
    };

    private final SiteSettingMapper settingMapper;
    private final ObjectMapper objectMapper;
    private final MediaReferenceGuard mediaReferenceGuard;

    public SettingsService(SiteSettingMapper settingMapper, ObjectMapper objectMapper,
                           MediaReferenceGuard mediaReferenceGuard) {
        this.settingMapper = settingMapper;
        this.objectMapper = objectMapper;
        this.mediaReferenceGuard = mediaReferenceGuard;
    }

    @Transactional(readOnly = true)
    public SiteSettings get() {
        SiteSettingEntity entity = settingMapper.selectSettings();
        if (entity == null) {
            throw ApiException.internalError();
        }
        return toView(entity);
    }

    @Transactional
    public SiteSettings save(JsonNode body) {
        SettingsValidator.ValidatedSettings validated = SettingsValidator.validate(body);

        SiteSettingEntity current = settingMapper.selectSettingsForUpdate();
        if (current == null) {
            throw ApiException.internalError();
        }
        if (validated.revision() != current.getRevision()) {
            throw ApiException.settingsConflict();
        }
        mediaReferenceGuard.lockAndRequireExisting(validated.referencedMediaKeys());

        SiteSettingEntity next = toEntity(validated);
        next.setStudio(validated.studio() == null ? current.getStudio() : writeJson(validated.studio()));
        next.setId(1L);
        next.setRevision(current.getRevision() + 1);
        next.setUpdatedAt(nowUtc());
        int updated = settingMapper.updateSettings(next, current.getRevision());
        if (updated != 1) {
            throw ApiException.settingsConflict();
        }
        return toView(next);
    }

    private SiteSettingEntity toEntity(SettingsValidator.ValidatedSettings validated) {
        SiteSettingEntity entity = new SiteSettingEntity();
        entity.setRevision(validated.revision());
        entity.setName(validated.name());
        entity.setLogo(validated.logo());
        entity.setAvatar(validated.avatar());
        entity.setSignature(validated.signature());
        entity.setBackgrounds(writeJson(validated.backgrounds()));
        entity.setAccent(validated.accent());
        entity.setFont(validated.font());
        entity.setOpacity(validated.opacity());
        entity.setBlur(validated.blur());
        entity.setMotion(validated.motion());
        entity.setParticles(validated.particles());
        entity.setNavigation(writeJson(validated.navigation()));
        entity.setModules(writeJson(validated.modules()));
        entity.setSocials(writeJson(validated.socials()));
        entity.setFooter(validated.footer());
        entity.setPlayer(writeJson(validated.player()));
        entity.setSeo(writeJson(validated.seo()));
        entity.setAnnouncement(validated.announcement());
        return entity;
    }

    private SiteSettings toView(SiteSettingEntity entity) {
        return new SiteSettings(
                entity.getRevision(),
                entity.getName(),
                entity.getLogo(),
                entity.getAvatar(),
                entity.getSignature(),
                readJson(entity.getBackgrounds(), STRING_MAP),
                entity.getAccent(),
                entity.getFont(),
                entity.getOpacity(),
                entity.getBlur(),
                entity.isMotion(),
                entity.isParticles(),
                readJson(entity.getNavigation(), STRING_LIST),
                readJson(entity.getModules(), STRING_LIST),
                readJson(entity.getSocials(), SOCIAL_LIST),
                entity.getFooter(),
                readJson(entity.getPlayer(), PlayerSettings.class),
                readJson(entity.getSeo(), SeoSettings.class),
                entity.getAnnouncement(),
                entity.getStudio() == null ? null : readJson(entity.getStudio(), JsonNode.class));
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize settings", ex);
        }
    }

    private <T> T readJson(String value, Class<T> type) {
        try {
            return objectMapper.readValue(value, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to deserialize settings", ex);
        }
    }

    private <T> T readJson(String value, TypeReference<T> type) {
        try {
            return objectMapper.readValue(value, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to deserialize settings", ex);
        }
    }

    private static LocalDateTime nowUtc() {
        return LocalDateTime.now(Clock.systemUTC()).truncatedTo(ChronoUnit.MILLIS);
    }

    static Map<String, String> parseBackgrounds(ObjectMapper objectMapper, String json) {
        if (json == null || json.isBlank()) {
            return Map.of();
        }
        try {
            LinkedHashMap<String, String> parsed = objectMapper.readValue(json, STRING_MAP);
            return parsed == null ? Map.of() : parsed;
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to deserialize settings backgrounds", ex);
        }
    }
}
