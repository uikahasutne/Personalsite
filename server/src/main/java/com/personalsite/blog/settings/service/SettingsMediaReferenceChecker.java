package com.personalsite.blog.settings.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalsite.blog.media.service.MediaReferenceChecker;
import com.personalsite.blog.settings.domain.SiteSettingEntity;
import com.personalsite.blog.settings.mapper.SiteSettingMapper;
import org.springframework.stereotype.Component;

import java.util.Map;

/**
 * Protects media referenced by the settings object: logo, avatar and any backgrounds value.
 * Runs inside the media delete transaction after the media row was locked, so concurrent
 * settings saves that add references are serialized by that row lock.
 */
@Component
public class SettingsMediaReferenceChecker implements MediaReferenceChecker {

    private final SiteSettingMapper settingMapper;
    private final ObjectMapper objectMapper;

    public SettingsMediaReferenceChecker(SiteSettingMapper settingMapper, ObjectMapper objectMapper) {
        this.settingMapper = settingMapper;
        this.objectMapper = objectMapper;
    }

    @Override
    public boolean isReferenced(String storageKey, String url) {
        if (url == null || url.isEmpty()) {
            return false;
        }
        SiteSettingEntity settings = settingMapper.selectSettings();
        if (settings == null) {
            return false;
        }
        if (url.equals(settings.getLogo()) || url.equals(settings.getAvatar())) {
            return true;
        }
        Map<String, String> backgrounds = SettingsService.parseBackgrounds(objectMapper, settings.getBackgrounds());
        for (String value : backgrounds.values()) {
            if (url.equals(value)) {
                return true;
            }
        }
        return false;
    }
}
