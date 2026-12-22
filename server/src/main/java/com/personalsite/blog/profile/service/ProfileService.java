package com.personalsite.blog.profile.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.personalsite.blog.common.error.ApiException;
import com.personalsite.blog.common.web.JsonFields;
import com.personalsite.blog.common.web.RequestParams;
import com.personalsite.blog.media.service.MediaReferenceGuard;
import com.personalsite.blog.media.service.MediaUrls;
import com.personalsite.blog.music.service.MomentTimes;
import com.personalsite.blog.profile.domain.ProfileEntity;
import com.personalsite.blog.profile.dto.ProfileView;
import com.personalsite.blog.profile.mapper.ProfileMapper;
import com.personalsite.blog.settings.dto.SocialLink;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class ProfileService {

    public static final int MAX_INTRO = 5000;
    public static final int MAX_TECH = 30;
    public static final int MAX_TECH_ITEM = 40;
    public static final int MAX_SOCIALS = 10;
    public static final int MAX_SOCIAL_LABEL = 40;
    private static final Set<String> TOP_FIELDS = JsonFields.fields("intro", "avatar", "socials", "techStack");
    private static final Set<String> SOCIAL_FIELDS = JsonFields.fields("label", "url");
    private static final TypeReference<List<String>> STRING_LIST = new TypeReference<>() {
    };
    private static final TypeReference<List<SocialLink>> SOCIAL_LIST = new TypeReference<>() {
    };

    private final ProfileMapper profileMapper;
    private final MediaReferenceGuard mediaReferenceGuard;
    private final ObjectMapper objectMapper;

    public ProfileService(ProfileMapper profileMapper, MediaReferenceGuard mediaReferenceGuard,
                          ObjectMapper objectMapper) {
        this.profileMapper = profileMapper;
        this.mediaReferenceGuard = mediaReferenceGuard;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public ProfileView get() {
        ProfileEntity entity = profileMapper.selectProfile();
        if (entity == null) {
            throw ApiException.internalError();
        }
        return toView(entity);
    }

    /**
     * Complete replacement of the profile singleton. Accepts exactly {intro,avatar,socials,techStack};
     * referenced media rows are locked in the shared order before the update so a concurrent media
     * delete is either observed (409) or rejected (400). Local media URLs referenced by the Markdown
     * intro are extracted with the same {@link MediaUrls#extractKeys(CharSequence...)} parser used
     * by articles, so embedded images are protected exactly like the avatar.
     *
     * Lock order: the singleton profile row is locked first (same pattern as site settings), then
     * every referenced media row by primary key in ascending id order via {@link MediaReferenceGuard}.
     * Media deletion locks its target media row first and only plain-reads profile inside its
     * snapshot, so no transaction holds a media lock while waiting for the profile row lock and
     * the two paths cannot deadlock.
     */
    @Transactional
    public ProfileView save(JsonNode body) {
        ValidatedProfile input = validate(body);
        ProfileEntity current = profileMapper.selectProfileForUpdate();
        if (current == null) {
            throw ApiException.internalError();
        }
        mediaReferenceGuard.lockAndRequireExisting(input.mediaKeys());
        current.setIntro(input.intro());
        current.setAvatar(input.avatar());
        if (input.photo() != null) current.setPhoto(input.photo());
        current.setSocials(writeJson(input.socials()));
        current.setTechStack(writeJson(input.techStack()));
        current.setUpdatedAt(MomentTimes.nowUtc());
        if (profileMapper.updateProfile(current) != 1) {
            throw ApiException.internalError();
        }
        return toView(current);
    }

    record ValidatedProfile(String intro, String avatar, String photo, List<SocialLink> socials, List<String> techStack,
                            Set<String> mediaKeys) {
    }

    static ValidatedProfile validate(JsonNode body) {
        JsonFields.requireExactFields(body, body.has("photo") ? JsonFields.fields("intro", "avatar", "photo", "socials", "techStack") : TOP_FIELDS);
        String intro = JsonFields.requireMaxText(body, "intro", MAX_INTRO);
        Set<String> mediaKeys = new LinkedHashSet<>();
        String avatar = JsonFields.optionalMedia(body, "avatar", mediaKeys);
        // Markdown intro may embed local media images; protect them with the article parser.
        mediaKeys.addAll(MediaUrls.extractKeys(intro));
        List<SocialLink> socials = validateSocials(body.get("socials"));
        List<String> techStack = JsonFields.shortTextList(body, "techStack", MAX_TECH, MAX_TECH_ITEM);
        return new ValidatedProfile(intro, avatar, body.has("photo") ? JsonFields.optionalMedia(body, "photo", mediaKeys) : null, socials, techStack, Set.copyOf(mediaKeys));
    }

    private static List<SocialLink> validateSocials(JsonNode node) {
        if (node == null || !node.isArray() || node.size() > MAX_SOCIALS) {
            throw ApiException.validation();
        }
        List<SocialLink> result = new ArrayList<>();
        for (JsonNode item : node) {
            JsonFields.requireExactFields(item, SOCIAL_FIELDS);
            String label = JsonFields.requireText(item, "label").strip();
            int labelLength = RequestParams.charCount(label);
            if (labelLength < 1 || labelLength > MAX_SOCIAL_LABEL) {
                throw ApiException.validation();
            }
            String url = JsonFields.requireText(item, "url").strip();
            if (!JsonFields.isValidHttpsUrl(url)) {
                throw ApiException.validation();
            }
            result.add(new SocialLink(label, url));
        }
        return List.copyOf(result);
    }

    private ProfileView toView(ProfileEntity entity) {
        return new ProfileView(
                entity.getIntro() == null ? "" : entity.getIntro(),
                entity.getAvatar() == null ? "" : entity.getAvatar(),
                entity.getPhoto(),
                readJson(entity.getSocials(), SOCIAL_LIST),
                readJson(entity.getTechStack(), STRING_LIST));
    }

    private String writeJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to serialize profile", ex);
        }
    }

    private <T> T readJson(String value, TypeReference<T> type) {
        if (value == null || value.isBlank()) {
            return null;
        }
        try {
            return objectMapper.readValue(value, type);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Unable to deserialize profile", ex);
        }
    }
}
