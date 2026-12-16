package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.http.ResponseEntity;

import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * Shared support for the T08B feature-module real-HTTP + real-MySQL tests. Every test creates
 * records whose title/text starts with a unique per-test prefix and the profile singleton is
 * snapshotted and restored, so only the test's own rows are touched.
 */
abstract class FeatureIntegrationSupport extends MediaIntegrationSupport {

    protected static final String PUBLIC_MOMENTS = "/api/v1/moments";
    protected static final String ADMIN_MOMENTS = "/api/v1/admin/moments";
    protected static final String PUBLIC_MUSIC = "/api/v1/music";
    protected static final String ADMIN_MUSIC = "/api/v1/admin/music";
    protected static final String PUBLIC_GAMES = "/api/v1/games";
    protected static final String ADMIN_GAMES = "/api/v1/admin/games";
    protected static final String PUBLIC_ALBUMS = "/api/v1/albums";
    protected static final String ADMIN_ALBUMS = "/api/v1/admin/albums";
    protected static final String PUBLIC_PHOTOS = "/api/v1/photos";
    protected static final String ADMIN_PHOTOS = "/api/v1/admin/photos";
    protected static final String PUBLIC_PROJECTS = "/api/v1/projects";
    protected static final String ADMIN_PROJECTS = "/api/v1/admin/projects";
    protected static final String PUBLIC_PROFILE = "/api/v1/profile";
    protected static final String ADMIN_PROFILE = "/api/v1/admin/profile";

    protected String featurePrefix;

    record ProfileSnapshot(String intro, String avatar, String socials, String techStack) {
    }

    private ProfileSnapshot originalProfile;

    @BeforeEach
    void setUpFeatureContext() {
        featurePrefix = "T08B-" + runToken + "-";
        originalProfile = jdbcTemplate.queryForObject(
                "SELECT intro, avatar, socials, tech_stack FROM profile WHERE id = 1",
                (rs, rowNum) -> new ProfileSnapshot(rs.getString("intro"), rs.getString("avatar"),
                        rs.getString("socials"), rs.getString("tech_stack")));
        assertNotNull(originalProfile, "seeded profile row exists");
    }

    @AfterEach
    void cleanupOwnFeatureRowsAndRestoreProfile() {
        String like = featurePrefix + "%";
        jdbcTemplate.update("DELETE FROM album_photo WHERE album_id IN (SELECT id FROM album WHERE title LIKE ?)", like);
        jdbcTemplate.update("DELETE FROM album WHERE title LIKE ?", like);
        // Moments created without text (images only) are identified by this run's own uploaded
        // media naming prefix; only keys from this run's uploads are matched, nothing else is touched.
        jdbcTemplate.update("DELETE FROM moment WHERE text LIKE ? OR EXISTS ("
                        + "SELECT 1 FROM media x WHERE x.original_name LIKE ? "
                        + "AND JSON_CONTAINS(moment.images, JSON_QUOTE(CONCAT('/api/v1/media/', x.storage_key))))",
                like, namePrefix + "%");
        jdbcTemplate.update("DELETE FROM music WHERE title LIKE ?", like);
        jdbcTemplate.update("DELETE FROM game WHERE title LIKE ?", like);
        jdbcTemplate.update("DELETE FROM project WHERE title LIKE ?", like);
        if (originalProfile != null) {
            jdbcTemplate.update("UPDATE profile SET intro = ?, avatar = ?, socials = ?, tech_stack = ? WHERE id = 1",
                    originalProfile.intro(), originalProfile.avatar(), originalProfile.socials(),
                    originalProfile.techStack());
        }
    }

    protected static java.util.List<String> textList(JsonNode arrayNode) {
        java.util.List<String> values = new java.util.ArrayList<>();
        arrayNode.forEach(item -> values.add(item.asText()));
        return values;
    }

    protected String title(String suffix) {
        return featurePrefix + suffix;
    }

    protected String mediaUrl(String filename) {
        ResponseEntity<JsonNode> uploaded = uploadPng(uniqueName(filename), 4, 3);
        assertEquals(201, uploaded.getStatusCode().value(), "upload media for feature test");
        assertNotNull(uploaded.getBody(), "uploaded media body");
        return uploaded.getBody().path("url").asText();
    }

    protected JsonNode createOk(String adminPath, Object payload) {
        ResponseEntity<JsonNode> response = postJson(adminPath, payload, adminToken);
        assertEquals(201, response.getStatusCode().value(), "create status for " + adminPath + ": " + response.getBody());
        assertNotNull(response.getBody(), "create body");
        return response.getBody();
    }

    protected JsonNode updateOk(String adminPath, String id, Object payload) {
        ResponseEntity<JsonNode> response = putJson(adminPath + "/" + id, payload, adminToken);
        assertEquals(200, response.getStatusCode().value(), "update status: " + response.getBody());
        assertNotNull(response.getBody(), "update body");
        return response.getBody();
    }

    protected void deleteOk(String adminPath, String id) {
        ResponseEntity<JsonNode> response = deleteJson(adminPath + "/" + id, adminToken);
        assertEquals(204, response.getStatusCode().value(), "delete status");
    }

    protected Map<String, Object> momentPayload(String text, java.util.List<String> images, Object sortOrder, Object published) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("text", text);
        body.put("images", images);
        if (sortOrder != null) {
            body.put("sortOrder", sortOrder);
        }
        if (published != null) {
            body.put("published", published);
        }
        return body;
    }

    protected Map<String, Object> musicPayload(String title, String artist, String album, String cover,
                                               String audioUrl, String externalUrl, Object sortOrder, Object published) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("artist", artist);
        body.put("album", album);
        body.put("cover", cover);
        body.put("audioUrl", audioUrl);
        body.put("externalUrl", externalUrl);
        if (sortOrder != null) {
            body.put("sortOrder", sortOrder);
        }
        if (published != null) {
            body.put("published", published);
        }
        return body;
    }

    protected Map<String, Object> gamePayload(String title, String cover, String description, String playStatus,
                                              Object rating, Object hours, String review, Object steamAppId,
                                              Object sortOrder, Object published) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("cover", cover);
        body.put("description", description);
        body.put("playStatus", playStatus);
        body.put("rating", rating);
        body.put("hours", hours);
        body.put("review", review);
        body.put("steamAppId", steamAppId);
        if (sortOrder != null) {
            body.put("sortOrder", sortOrder);
        }
        if (published != null) {
            body.put("published", published);
        }
        return body;
    }

    protected Map<String, Object> albumPayload(String title, String description, String cover, Object sortOrder, Object published) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("description", description);
        body.put("cover", cover);
        if (sortOrder != null) {
            body.put("sortOrder", sortOrder);
        }
        if (published != null) {
            body.put("published", published);
        }
        return body;
    }

    protected Map<String, Object> photoPayload(String albumId, String image, String caption, Object sortOrder, Object published) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("albumId", albumId);
        body.put("image", image);
        body.put("caption", caption);
        if (sortOrder != null) {
            body.put("sortOrder", sortOrder);
        }
        if (published != null) {
            body.put("published", published);
        }
        return body;
    }

    protected Map<String, Object> projectPayload(String title, String cover, String description, java.util.List<String> techStack,
                                                 String repoUrl, String demoUrl, String status, Object sortOrder, Object published) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("title", title);
        body.put("cover", cover);
        body.put("description", description);
        body.put("techStack", techStack);
        body.put("repoUrl", repoUrl);
        body.put("demoUrl", demoUrl);
        body.put("status", status);
        if (sortOrder != null) {
            body.put("sortOrder", sortOrder);
        }
        if (published != null) {
            body.put("published", published);
        }
        return body;
    }
}
