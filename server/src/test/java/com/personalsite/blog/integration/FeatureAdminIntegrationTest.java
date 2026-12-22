package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.support.LocalTestEnvironment;
import com.personalsite.blog.support.TestJwtFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.auth.rate-limit.max-attempts=1000",
                "app.auth.rate-limit.window=PT1M"
        })
@ContextConfiguration(initializers = LocalTestEnvironment.Initializer.class)
class FeatureAdminIntegrationTest extends FeatureIntegrationSupport {

    private List<String> channelIds(String channel) {
        var page = getJson(PUBLIC_MOMENTS + "?size=100&channel=" + channel, null);
        assertEquals(200, page.getStatusCode().value());
        return page.getBody().path("items").findValuesAsText("id");
    }

    @Test
    void momentChannelFiltersPublishedEntriesAndPreservesLegacyUpdates() {
        var body = momentPayload(title("trip"), List.of(), 1, true);
        body.put("channel", "trips");
        String id = createOk(ADMIN_MOMENTS, body).path("id").asText();
        assertTrue(channelIds("trips").contains(id));
        assertFalse(channelIds("timeline").contains(id));
        body.remove("channel");
        assertEquals("trips", updateOk(ADMIN_MOMENTS, id, body).path("channel").asText());
        body.put("channel", "screen");
        updateOk(ADMIN_MOMENTS, id, body);
        assertTrue(channelIds("screen").contains(id));
        body.put("channel", "unknown");
        assertError(postJson(ADMIN_MOMENTS, body, adminToken), 400, "VALIDATION_ERROR");
    }

    @Test
    void adminCrudRoundTripAndUpdatePersistsAcrossRequests() {
        // Moment with text and images, trimmed/normalized business fields.
        String image1 = mediaUrl("m1.png");
        String image2 = mediaUrl("m2.png");
        JsonNode moment = createOk(ADMIN_MOMENTS, momentPayload(title("crud-moment"), List.of(image1, image2), 3, false));
        String momentId = moment.path("id").asText();
        assertEquals(3, moment.path("sortOrder").asInt());
        assertFalse(moment.path("published").asBoolean());
        assertEquals(2, moment.path("images").size());
        JsonNode gotMoment = getJson(ADMIN_MOMENTS + "/" + momentId, adminToken).getBody();
        assertEquals(moment, gotMoment, "admin GET returns the stored row");
        JsonNode updatedMoment = updateOk(ADMIN_MOMENTS, momentId, momentPayload(title("crud-moment-v2"), List.of(image1), 7, true));
        assertEquals(momentId, updatedMoment.path("id").asText());
        assertEquals(title("crud-moment-v2"), updatedMoment.path("text").asText());
        assertEquals(7, updatedMoment.path("sortOrder").asInt());
        assertTrue(updatedMoment.path("published").asBoolean());
        assertEquals(1, updatedMoment.path("images").size());
        assertEquals(updatedMoment, getJson(ADMIN_MOMENTS + "/" + momentId, adminToken).getBody());
        assertNotNull(updatedMoment.path("publishedAt").textValue(), "publishing sets publishedAt");
        deleteOk(ADMIN_MOMENTS, momentId);
        assertError(getJson(ADMIN_MOMENTS + "/" + momentId, adminToken), 404, "RESOURCE_NOT_FOUND");
        assertError(deleteJson(ADMIN_MOMENTS + "/" + momentId, adminToken), 404, "RESOURCE_NOT_FOUND");

        // Defaults: sortOrder defaults 0 and published defaults false when omitted.
        Map<String, Object> minimalMoment = new LinkedHashMap<>();
        minimalMoment.put("text", title("minimal"));
        JsonNode minimal = createOk(ADMIN_MOMENTS, minimalMoment);
        assertEquals(0, minimal.path("sortOrder").asInt());
        assertFalse(minimal.path("published").asBoolean());
        assertEquals(0, minimal.path("images").size());

        // Music CRUD
        String cover = mediaUrl("cover.png");
        JsonNode music = createOk(ADMIN_MUSIC, musicPayload("  " + title("song") + "  ", "  Artist  ", " Album ", cover,
                "https://cdn.example.com/audio.mp3", "", 2, true));
        assertEquals(title("song"), music.path("title").asText(), "title trimmed");
        assertEquals("Artist", music.path("artist").asText(), "artist trimmed");
        assertEquals("Album", music.path("album").asText());
        assertEquals(cover, music.path("cover").asText());
        assertEquals("https://cdn.example.com/audio.mp3", music.path("audioUrl").asText());
        JsonNode musicV2 = updateOk(ADMIN_MUSIC, music.path("id").asText(), musicPayload(title("song-v2"), "Artist2", "",
                "", "", "https://example.com/watch", 5, false));
        assertEquals("", musicV2.path("cover").asText(), "cover cleared");
        assertEquals("", musicV2.path("album").asText());
        assertTrue(musicV2.path("audioUrl").asText().isEmpty());
        deleteOk(ADMIN_MUSIC, music.path("id").asText());

        // Game CRUD with numeric handling
        JsonNode game = createOk(ADMIN_GAMES, gamePayload(title("game"), cover, "  desc ", "COMPLETED", 9.0, 100,
                "  great  ", " 730 ", 1, true));
        assertEquals("desc", game.path("description").asText());
        assertEquals("great", game.path("review").asText());
        assertEquals("730", game.path("steamAppId").asText(), "steamAppId trimmed");
        assertEquals(9.0, game.path("rating").asDouble());
        assertTrue(game.path("rating").asText().matches("\\d+(\\.\\d)?"), "rating is a JSON number with at most one decimal");
        JsonNode gameV2 = updateOk(ADMIN_GAMES, game.path("id").asText(),
                gamePayload(title("game"), "", "", "DROPPED", "7.5", "3.5", "", "", 1, false));
        assertTrue(gameV2.path("rating").isNumber(), "rating numeric");
        assertEquals("7.5", gameV2.path("rating").asText());
        assertEquals("3.5", gameV2.path("hours").asText());
        assertTrue(gameV2.path("steamAppId").isNull(), "empty steamAppId normalized to null");
        assertTrue(gameV2.path("rating").asText().matches("\\d+(\\.\\d)?"));
        deleteOk(ADMIN_GAMES, game.path("id").asText());

        // Album + Photo CRUD with server-read dimensions
        JsonNode album = createOk(ADMIN_ALBUMS, albumPayload(title("album"), " desc ", "", 4, true));
        assertEquals("desc", album.path("description").asText());
        JsonNode photo = createOk(ADMIN_PHOTOS, photoPayload(album.path("id").asText(), image1, " cap ", 1, true));
        assertEquals("cap", photo.path("caption").asText());
        assertEquals(4, photo.path("width").asInt());
        assertEquals(3, photo.path("height").asInt());
        // Changing image re-reads dimensions from media (upload 6x2).
        ResponseEntity<JsonNode> uploaded2 = uploadPng(uniqueName("wide.png"), 6, 2);
        String wideUrl = uploaded2.getBody().path("url").asText();
        JsonNode photoV2 = updateOk(ADMIN_PHOTOS, photo.path("id").asText(), photoPayload(album.path("id").asText(), wideUrl, "cap2", 2, false));
        assertEquals(6, photoV2.path("width").asInt(), "dimensions re-read on update");
        assertEquals(2, photoV2.path("height").asInt());
        // Client-supplied width/height are rejected as unknown fields.
        Map<String, Object> withDims = photoPayload(album.path("id").asText(), wideUrl, "x", 0, false);
        withDims.put("width", 999);
        assertError(postJson(ADMIN_PHOTOS, withDims, adminToken), 400, "VALIDATION_ERROR");
        // Album non-empty => 409 RESOURCE_IN_USE; after deleting photo it deletes 204.
        assertError(deleteJson(ADMIN_ALBUMS + "/" + album.path("id").asText(), adminToken), 409, "RESOURCE_IN_USE");
        deleteOk(ADMIN_PHOTOS, photo.path("id").asText());
        deleteOk(ADMIN_ALBUMS, album.path("id").asText());

        // Project CRUD
        JsonNode project = createOk(ADMIN_PROJECTS, projectPayload(" " + title("proj") + " ", cover, " d ",
                List.of(" Java ", "Vue", "Java", "Vue"), " https://github.com/example/repo ", "https://example.com/demo",
                "COMPLETED", 0, true));
        assertEquals(title("proj"), project.path("title").asText());
        assertEquals("d", project.path("description").asText());
        assertEquals(List.of("Java", "Vue"), textList(project.path("techStack")));
        assertEquals("https://github.com/example/repo", project.path("repoUrl").asText());
        JsonNode projectV2 = updateOk(ADMIN_PROJECTS, project.path("id").asText(), projectPayload(title("proj-v2"), "",
                "", List.of(), "", "", "ARCHIVED", 9, false));
        assertEquals(0, projectV2.path("techStack").size());
        assertEquals("", projectV2.path("repoUrl").asText());
        assertEquals("ARCHIVED", projectV2.path("status").asText());
        deleteOk(ADMIN_PROJECTS, project.path("id").asText());

        // Missing / invalid ids
        for (String kind : List.of(ADMIN_MOMENTS, ADMIN_MUSIC, ADMIN_GAMES, ADMIN_ALBUMS, ADMIN_PHOTOS, ADMIN_PROJECTS)) {
            assertError(getJson(kind + "/9223372036854775807", adminToken), 404, "RESOURCE_NOT_FOUND");
            assertError(getJson(kind + "/not-a-number", adminToken), 400, "VALIDATION_ERROR");
            assertError(deleteJson(kind + "/9223372036854775807", adminToken), 404, "RESOURCE_NOT_FOUND");
            assertError(deleteJson(kind + "/-1", adminToken), 400, "VALIDATION_ERROR");
        }
    }

    @Test
    void validationRejectsInvalidInputsForEveryModuleWithoutPersisting() {
        String media = mediaUrl("valid.png");
        String albumId = createOk(ADMIN_ALBUMS, albumPayload(title("validation-album"), "", "", 0, false)).path("id").asText();
        long albumsBefore = countRows("album", featurePrefix + "%");

        // ---- Moments ----
        List<Object> badMoments = new ArrayList<>();
        badMoments.add(momentPayload("", List.of(), 0, false));
        badMoments.add(momentPayload("t".repeat(5001), List.of(), 0, false));
        badMoments.add(momentPayload("ok", List.of("https://example.com/a.png"), 0, false));
        badMoments.add(momentPayload("ok", List.of("/api/v1/media/ABCDEF0123456789abcdef0123456789"), 0, false));
        List<String> thirteen = new ArrayList<>();
        for (int i = 0; i < 13; i++) {
            thirteen.add(media);
        }
        badMoments.add(momentPayload("ok", thirteen, 0, false));
        badMoments.add(momentPayload("ok", List.of(), -1, false));
        badMoments.add(momentPayload("ok", List.of(), 1.5, false));
        badMoments.add(momentPayload("ok", List.of(), 0, "true"));
        Map<String, Object> unknown = momentPayload("ok", List.of(), 0, false);
        unknown.put("extra", "x");
        badMoments.add(unknown);
        Map<String, Object> missingPublished = momentPayload("ok", List.of(), 0, null);
        missingPublished.put("published", null);
        badMoments.add(missingPublished);
        for (Object bad : badMoments) {
            assertError(postJson(ADMIN_MOMENTS, bad, adminToken), 400, "VALIDATION_ERROR");
        }
        assertError(postJson(ADMIN_MOMENTS, Map.of("text", 123, "images", List.of()), adminToken), 400, "VALIDATION_ERROR");
        assertError(postJson(ADMIN_MOMENTS, Map.of("text", "ok", "images", "not-array"), adminToken), 400, "VALIDATION_ERROR");
        assertError(postRaw(ADMIN_MOMENTS, "{", MediaTypeJson.JSON, adminToken), 400, "VALIDATION_ERROR");
        // Blank text with at least one image IS valid.
        JsonNode imageOnly = createOk(ADMIN_MOMENTS, momentPayload("   ", List.of(media), 0, false));
        assertEquals("   ", imageOnly.path("text").asText(), "text stored as plain text");

        // ---- Music ----
        List<Object> badMusic = new ArrayList<>();
        badMusic.add(musicPayload("", "a", "", "", "https://example.com/a.mp3", "", 0, false));
        badMusic.add(musicPayload("   ", "a", "", "", "", "https://example.com/a", 0, false));
        badMusic.add(musicPayload("t".repeat(151), "a", "", "", "", "https://example.com/a", 0, false));
        badMusic.add(musicPayload("t", "", "", "", "", "https://example.com/a", 0, false));
        badMusic.add(musicPayload("t", "a".repeat(151), "", "", "", "https://example.com/a", 0, false));
        badMusic.add(musicPayload("t", "a", "x".repeat(151), "", "", "https://example.com/a", 0, false));
        badMusic.add(musicPayload("t", "a", "", "", "", "", 0, false)); // no source
        badMusic.add(musicPayload("t", "a", "", "", "http://example.com/a.mp3", "", 0, false));
        badMusic.add(musicPayload("t", "a", "", "", "javascript:alert(1)", "", 0, false));
        badMusic.add(musicPayload("t", "a", "", "", "https://user:pass@example.com/a.mp3", "", 0, false));
        badMusic.add(musicPayload("t", "a", "", "", "https://example.com/" + "a".repeat(490), "", 0, false));
        badMusic.add(musicPayload("t", "a", "", "", "https://example.com/a b.mp3", "", 0, false));
        badMusic.add(musicPayload("t", "a", "", "https://example.com/cover.png", "https://example.com/a.mp3", "", 0, false));
        badMusic.add(musicPayload("t", "a", "", "/api/v1/media/zzzz", "", "https://example.com/a", 0, false));
        badMusic.add(musicPayload("t", "a", "", "", "relative/audio.mp3", "", 0, false));
        Map<String, Object> unknownMusic = musicPayload("t", "a", "", "", "", "https://example.com/a", 0, false);
        unknownMusic.put("lyrics", "x");
        badMusic.add(unknownMusic);
        for (Object bad : badMusic) {
            assertError(postJson(ADMIN_MUSIC, bad, adminToken), 400, "VALIDATION_ERROR");
        }

        // ---- Games ----
        List<Object> badGames = new ArrayList<>();
        badGames.add(gamePayload("", "", "", "PLAYING", null, 0, "", null, 0, false));
        badGames.add(gamePayload("t".repeat(151), "", "", "PLAYING", null, 0, "", null, 0, false));
        badGames.add(gamePayload("g", "", "d".repeat(5001), "PLAYING", null, 0, "", null, 0, false));
        badGames.add(gamePayload("g", "", "", "playing", null, 0, "", null, 0, false));
        badGames.add(gamePayload("g", "", "", "UNKNOWN", null, 0, "", null, 0, false));
        badGames.add(gamePayload("g", "", "", null, null, 0, "", null, 0, false));
        badGames.add(gamePayload("g", "", "", "PLAYING", 10.1, 0, "", null, 0, false));
        badGames.add(gamePayload("g", "", "", "PLAYING", -0.1, 0, "", null, 0, false));
        badGames.add(gamePayload("g", "", "", "PLAYING", 8.55, 0, "", null, 0, false));
        badGames.add(gamePayload("g", "", "", "PLAYING", "abc", 0, "", null, 0, false));
        badGames.add(gamePayload("g", "", "", "PLAYING", null, -1, "", null, 0, false));
        badGames.add(gamePayload("g", "", "", "PLAYING", null, 1.25, "", null, 0, false));
        badGames.add(gamePayload("g", "", "", "PLAYING", null, "NaN", "", null, 0, false));
        badGames.add(gamePayload("g", "", "", "PLAYING", null, null, "", null, 0, false));
        badGames.add(gamePayload("g", "", "r".repeat(5001), "PLAYING", null, 0, "", null, 0, false));
        badGames.add(gamePayload("g", "", "", "PLAYING", null, 0, "", "abc", 0, false));
        badGames.add(gamePayload("g", "", "", "PLAYING", null, 0, "", 123, 0, false));
        badGames.add(gamePayload("g", "", "", "PLAYING", null, 0, "", "123456789012345678901234567890123", 0, false));
        badGames.add(gamePayload("g", "https://example.com/c.png", "", "PLAYING", null, 0, "", null, 0, false));
        for (Object bad : badGames) {
            assertError(postJson(ADMIN_GAMES, bad, adminToken), 400, "VALIDATION_ERROR");
        }
        // Rating as a one-decimal string is accepted and normalized numerically.
        JsonNode stringRating = createOk(ADMIN_GAMES, gamePayload(title("g-str"), "", "", "PAUSED", "8.5", "2.0", "", null, 0, false));
        assertEquals("8.5", stringRating.path("rating").asText());

        // ---- Albums / Photos ----
        assertError(postJson(ADMIN_ALBUMS, albumPayload("", "", "", 0, false), adminToken), 400, "VALIDATION_ERROR");
        assertError(postJson(ADMIN_ALBUMS, albumPayload("t".repeat(151), "", "", 0, false), adminToken), 400, "VALIDATION_ERROR");
        assertError(postJson(ADMIN_ALBUMS, albumPayload("ok", "d".repeat(5001), "", 0, false), adminToken), 400, "VALIDATION_ERROR");
        assertError(postJson(ADMIN_ALBUMS, albumPayload("ok", "", "https://example.com/c.png", 0, false), adminToken), 400, "VALIDATION_ERROR");
        assertError(postJson(ADMIN_PHOTOS, photoPayload("", media, "", 0, false), adminToken), 400, "VALIDATION_ERROR");
        assertError(postJson(ADMIN_PHOTOS, photoPayload("abc", media, "", 0, false), adminToken), 400, "VALIDATION_ERROR");
        assertError(postJson(ADMIN_PHOTOS, photoPayload("9223372036854775807", media, "", 0, false), adminToken), 400, "VALIDATION_ERROR");
        assertError(postJson(ADMIN_PHOTOS, photoPayload(albumId, "https://example.com/p.png", "", 0, false), adminToken), 400, "VALIDATION_ERROR");
        assertError(postJson(ADMIN_PHOTOS, photoPayload(albumId, "", "", 0, false), adminToken), 400, "VALIDATION_ERROR");
        assertError(postJson(ADMIN_PHOTOS, photoPayload(albumId, media, "c".repeat(501), 0, false), adminToken), 400, "VALIDATION_ERROR");
        assertError(postJson(ADMIN_PHOTOS, photoPayload(albumId, media, "ok", 0, "x"), adminToken), 400, "VALIDATION_ERROR");
        // Missing media key (valid format, not uploaded) rejected as validation error.
        assertError(postJson(ADMIN_PHOTOS, photoPayload(albumId, "/api/v1/media/ffffffffffffffffffffffffffffffff", "", 0, false), adminToken), 400, "VALIDATION_ERROR");

        // ---- Projects ----
        List<Object> badProjects = new ArrayList<>();
        badProjects.add(projectPayload("", "", "", List.of(), "", "", "ACTIVE", 0, false));
        badProjects.add(projectPayload("t".repeat(151), "", "", List.of(), "", "", "ACTIVE", 0, false));
        badProjects.add(projectPayload("p", "", "d".repeat(5001), List.of(), "", "", "ACTIVE", 0, false));
        badProjects.add(projectPayload("p", "", "", List.of(""), "", "", "ACTIVE", 0, false));
        badProjects.add(projectPayload("p", "", "", List.of("   "), "", "", "ACTIVE", 0, false));
        badProjects.add(projectPayload("p", "", "", List.of("x".repeat(41)), "", "", "ACTIVE", 0, false));
        List<String> thirtyOne = new ArrayList<>();
        for (int i = 0; i < 31; i++) {
            thirtyOne.add("t" + i);
        }
        badProjects.add(projectPayload("p", "", "", thirtyOne, "", "", "ACTIVE", 0, false));
        Map<String, Object> badTech = projectPayload("p", "", "", List.of(), "", "", "ACTIVE", 0, false);
        badTech.put("techStack", "not-array");
        badProjects.add(badTech);
        badProjects.add(projectPayload("p", "", "", List.of(), "http://github.com/x", "", "ACTIVE", 0, false));
        badProjects.add(projectPayload("p", "", "", List.of(), "https://u:p@github.com/x", "", "ACTIVE", 0, false));
        badProjects.add(projectPayload("p", "", "", List.of(), "ftp://example.com/x", "", "ACTIVE", 0, false));
        badProjects.add(projectPayload("p", "", "", List.of(), "", "https://example.com/" + "x".repeat(490), "ACTIVE", 0, false));
        badProjects.add(projectPayload("p", "", "", List.of(), "", "", "DONE", 0, false));
        badProjects.add(projectPayload("p", "", "", List.of(), "", "", null, 0, false));
        for (Object bad : badProjects) {
            assertError(postJson(ADMIN_PROJECTS, bad, adminToken), 400, "VALIDATION_ERROR");
        }
        // 30 deduplicated entries accepted; duplicates do not count toward the limit.
        List<String> thirty = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            thirty.add("tech-" + i);
        }
        JsonNode thirtyOk = createOk(ADMIN_PROJECTS, projectPayload(title("p30"), "", "", thirty, "", "", "PLANNED", 0, false));
        assertEquals(30, thirtyOk.path("techStack").size());
        List<String> thirtyPlusDup = new ArrayList<>(thirty);
        thirtyPlusDup.add("tech-0");
        JsonNode dedupOk = createOk(ADMIN_PROJECTS, projectPayload(title("p30dup"), "", "", thirtyPlusDup, "", "", "PLANNED", 0, false));
        assertEquals(30, dedupOk.path("techStack").size(), "duplicates removed before limit check");

        // Nothing above created an album; only the explicit validation album exists.
        assertEquals(albumsBefore, countRows("album", featurePrefix + "%"));
        Long momentRows = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM moment WHERE text LIKE ? OR images LIKE ?", Long.class, featurePrefix + "%", "%" + media + "%");
        assertEquals(1L, momentRows, "only the image-only moment persisted");
        assertEquals(0, countRows("music", featurePrefix + "%"), "no invalid music persisted");
        assertEquals(1, countRows("game", featurePrefix + "%"), "only the string-rating game persisted");
        assertEquals(2, countRows("project", featurePrefix + "%"), "no invalid project persisted");
        Long photos = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM album_photo p JOIN album a ON a.id = p.album_id "
                + "WHERE a.title LIKE ?", Long.class, featurePrefix + "%");
        assertEquals(0L, photos, "no photo persisted");
    }

    @Test
    void profileSingletonValidatesAndPersists() {
        String avatar = mediaUrl("avatar.png");
        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("intro", "## 你好\n\n" + title("intro"));
        payload.put("avatar", avatar);
        payload.put("socials", List.of(Map.of("label", " GitHub ", "url", " https://github.com/example ")));
        payload.put("techStack", List.of(" Java ", "Vue", "Java", "Rust"));
        ResponseEntity<JsonNode> savedResponse = putJson(ADMIN_PROFILE, payload, adminToken);
        assertEquals(200, savedResponse.getStatusCode().value(), "profile save: " + savedResponse.getBody());
        JsonNode saved = savedResponse.getBody();
        assertEquals(4, saved.size());
        assertEquals("## 你好\n\n" + title("intro"), saved.path("intro").asText(), "Markdown intro stored verbatim");
        assertEquals(avatar, saved.path("avatar").asText());
        assertEquals(1, saved.path("socials").size());
        assertEquals("GitHub", saved.path("socials").get(0).path("label").asText());
        assertEquals("https://github.com/example", saved.path("socials").get(0).path("url").asText());
        assertEquals(List.of("Java", "Vue", "Rust"), textList(saved.path("techStack")));
        assertEquals(saved, getJson(PUBLIC_PROFILE, null).getBody(), "public profile reflects save");
        assertEquals(saved, getJson(ADMIN_PROFILE, adminToken).getBody(), "admin profile reflects save");

        // Defaults: empty avatar/socials inherited by frontend (stored as empty values).
        Map<String, Object> defaults = new LinkedHashMap<>();
        defaults.put("intro", "");
        defaults.put("avatar", "");
        defaults.put("socials", List.of());
        defaults.put("techStack", List.of());
        ResponseEntity<JsonNode> cleared = putJson(ADMIN_PROFILE, defaults, adminToken);
        assertEquals(200, cleared.getStatusCode().value());
        assertEquals("", cleared.getBody().path("intro").asText());
        assertEquals("", cleared.getBody().path("avatar").asText());
        assertEquals(0, cleared.getBody().path("socials").size());
        assertEquals(0, cleared.getBody().path("techStack").size());

        // Invalid profile payloads
        List<Object> badPayloads = new ArrayList<>();
        Map<String, Object> missing = new LinkedHashMap<>(defaults);
        missing.remove("techStack");
        badPayloads.add(missing);
        Map<String, Object> extra = new LinkedHashMap<>(defaults);
        extra.put("name", "x");
        badPayloads.add(extra);
        Map<String, Object> longIntro = new LinkedHashMap<>(defaults);
        longIntro.put("intro", "x".repeat(5001));
        badPayloads.add(longIntro);
        Map<String, Object> externalAvatar = new LinkedHashMap<>(defaults);
        externalAvatar.put("avatar", "https://example.com/a.png");
        badPayloads.add(externalAvatar);
        Map<String, Object> badSocialUrl = new LinkedHashMap<>(defaults);
        badSocialUrl.put("socials", List.of(Map.of("label", "x", "url", "http://example.com")));
        badPayloads.add(badSocialUrl);
        Map<String, Object> credSocialUrl = new LinkedHashMap<>(defaults);
        credSocialUrl.put("socials", List.of(Map.of("label", "x", "url", "https://u:p@example.com")));
        badPayloads.add(credSocialUrl);
        Map<String, Object> emptyLabel = new LinkedHashMap<>(defaults);
        emptyLabel.put("socials", List.of(Map.of("label", "  ", "url", "https://example.com")));
        badPayloads.add(emptyLabel);
        Map<String, Object> longLabel = new LinkedHashMap<>(defaults);
        longLabel.put("socials", List.of(Map.of("label", "l".repeat(41), "url", "https://example.com")));
        badPayloads.add(longLabel);
        List<Map<String, String>> elevenSocials = new ArrayList<>();
        for (int i = 0; i < 11; i++) {
            elevenSocials.add(Map.of("label", "s" + i, "url", "https://example.com/" + i));
        }
        Map<String, Object> tooManySocials = new LinkedHashMap<>(defaults);
        tooManySocials.put("socials", elevenSocials);
        badPayloads.add(tooManySocials);
        Map<String, Object> socialExtra = new LinkedHashMap<>(defaults);
        socialExtra.put("socials", List.of(Map.of("label", "x", "url", "https://example.com", "icon", "x")));
        badPayloads.add(socialExtra);
        Map<String, Object> longTech = new LinkedHashMap<>(defaults);
        longTech.put("techStack", List.of("t".repeat(41)));
        badPayloads.add(longTech);
        List<String> thirtyOne = new ArrayList<>();
        for (int i = 0; i < 31; i++) {
            thirtyOne.add("t" + i);
        }
        Map<String, Object> tooManyTech = new LinkedHashMap<>(defaults);
        tooManyTech.put("techStack", thirtyOne);
        badPayloads.add(tooManyTech);
        Map<String, Object> typeTech = new LinkedHashMap<>(defaults);
        typeTech.put("techStack", List.of(1));
        badPayloads.add(typeTech);
        Map<String, Object> nullIntro = new LinkedHashMap<>(defaults);
        nullIntro.put("intro", null);
        badPayloads.add(nullIntro);
        for (Object bad : badPayloads) {
            assertError(putJson(ADMIN_PROFILE, bad, adminToken), 400, "VALIDATION_ERROR");
        }
        // Rejected writes left the cleared profile unchanged.
        assertEquals("", getJson(PUBLIC_PROFILE, null).getBody().path("intro").asText());
        assertError(getJson(PUBLIC_PROFILE + "?x=1", null), 400, "VALIDATION_ERROR");
        assertError(getJson(ADMIN_PROFILE + "?x=1", adminToken), 400, "VALIDATION_ERROR");
    }

    @Test
    void adminEndpointsRequireAdminBearerTokenForEveryModule() {
        String username = LocalTestEnvironment.required("ADMIN_USERNAME");
        String secret = LocalTestEnvironment.required("JWT_SECRET");
        Integer version = jdbcTemplate.queryForObject(
                "SELECT token_version FROM admin_user WHERE username = ?", Integer.class, username);
        int currentVersion = version == null ? 0 : version;
        Instant now = Instant.now();
        String userToken = TestJwtFactory.token(username, "USER", currentVersion,
                now, now.plusSeconds(600), "personal-blog", secret);
        String expiredAdminToken = TestJwtFactory.token(username, "ADMIN", currentVersion,
                now.minusSeconds(1800), now.minusSeconds(900), "personal-blog", secret);

        for (String adminPath : List.of(ADMIN_MOMENTS, ADMIN_MUSIC, ADMIN_GAMES, ADMIN_ALBUMS, ADMIN_PHOTOS, ADMIN_PROJECTS)) {
            assertError(getJson(adminPath, null), 401, "UNAUTHORIZED");
            assertError(getJson(adminPath, "not-a-jwt"), 401, "UNAUTHORIZED");
            assertError(getJson(adminPath, expiredAdminToken), 401, "UNAUTHORIZED");
            assertError(getJson(adminPath, userToken), 403, "FORBIDDEN");
            assertError(getJson(adminPath + "/1", null), 401, "UNAUTHORIZED");
            assertError(getJson(adminPath + "/1", userToken), 403, "FORBIDDEN");
            assertError(postJson(adminPath, Map.of(), null), 401, "UNAUTHORIZED");
            assertError(postJson(adminPath, Map.of(), userToken), 403, "FORBIDDEN");
            assertError(putJson(adminPath + "/1", Map.of(), null), 401, "UNAUTHORIZED");
            assertError(putJson(adminPath + "/1", Map.of(), userToken), 403, "FORBIDDEN");
            assertError(deleteJson(adminPath + "/1", null), 401, "UNAUTHORIZED");
            assertError(deleteJson(adminPath + "/1", userToken), 403, "FORBIDDEN");
            assertEquals(200, getJson(adminPath, adminToken).getStatusCode().value(), "admin token works " + adminPath);
        }
        assertError(getJson(ADMIN_PROFILE, null), 401, "UNAUTHORIZED");
        assertError(getJson(ADMIN_PROFILE, expiredAdminToken), 401, "UNAUTHORIZED");
        assertError(getJson(ADMIN_PROFILE, userToken), 403, "FORBIDDEN");
        assertError(putJson(ADMIN_PROFILE, Map.of(), null), 401, "UNAUTHORIZED");
        assertError(putJson(ADMIN_PROFILE, Map.of(), userToken), 403, "FORBIDDEN");
        // Public endpoints stay open without a token.
        for (String publicPath : List.of(PUBLIC_MOMENTS, PUBLIC_MUSIC, PUBLIC_GAMES, PUBLIC_ALBUMS, PUBLIC_PHOTOS,
                PUBLIC_PROJECTS, PUBLIC_PROFILE)) {
            assertEquals(200, getJson(publicPath, null).getStatusCode().value(), "public open " + publicPath);
        }
        // Forbidden creates persisted nothing.
        assertEquals(0, countRows("music", featurePrefix + "%"));
        assertEquals(0, countRows("game", featurePrefix + "%"));
        assertEquals(0, countRows("project", featurePrefix + "%"));
    }

    private long countRows(String table, String pattern) {
        return countRows(table, "title", pattern);
    }

    private long countRows(String table, String column, String pattern) {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + column + " LIKE ?", Long.class, pattern);
        return count == null ? 0 : count;
    }

    /** MediaType holder to avoid importing Spring's MediaType in many payload assertions. */
    private static final class MediaTypeJson {
        static final org.springframework.http.MediaType JSON = org.springframework.http.MediaType.APPLICATION_JSON;
    }
}
