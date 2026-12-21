package com.personalsite.blog.integration;

import com.personalsite.blog.settings.service.SettingsService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import java.nio.charset.StandardCharsets;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.personalsite.blog.support.LocalTestEnvironment;
import com.personalsite.blog.support.TestJwtFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;

import java.net.URI;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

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
class SettingsIntegrationTest extends SettingsIntegrationSupport {

    private static final String MISSING_MEDIA_URL = "/api/v1/media/ffffffffffffffffffffffffffffffff";

    @Test
    void publicAndAdminReturnSameObject() {
        ResponseEntity<JsonNode> publicResponse = getJson(PUBLIC_SETTINGS, null);
        assertEquals(200, publicResponse.getStatusCode().value(), "public settings status");
        assertTrue(MediaType.APPLICATION_JSON.isCompatibleWith(publicResponse.getHeaders().getContentType()),
                "settings response is JSON");
        JsonNode body = publicResponse.getBody();
        assertNotNull(body);
        assertSettingsShape(body);

        ResponseEntity<JsonNode> adminResponse = getJson(ADMIN_SETTINGS, adminToken);
        assertEquals(200, adminResponse.getStatusCode().value(), "admin settings status");
        assertEquals(body, adminResponse.getBody(), "public and admin return the same object");
    }

    // Use a connection-local shadow table so the real V4 seed is exercised even after
    // browser tests have saved settings. The persistent singleton is never reset.
    @Test
    void defaultsAreSeeded(
            @Autowired PlatformTransactionManager tx,
            @Autowired SettingsService service)
            throws Exception {
        var resource = new ClassPathResource(
                "db/migration/V4__create_site_setting_and_media_cleanup.sql");
        String migration = resource.getContentAsString(StandardCharsets.UTF_8);
        String ddl = migration.substring(migration.indexOf("CREATE TABLE site_setting"),
                migration.indexOf(';', migration.indexOf("CREATE TABLE site_setting")));
        String studioMigration = new ClassPathResource("db/migration/V6__studio_settings.sql")
                .getContentAsString(StandardCharsets.UTF_8);
        int start = migration.indexOf("INSERT INTO site_setting");
        String seed = migration.substring(start, migration.indexOf(';', start));
        JsonNode body = new TransactionTemplate(tx).execute(status -> {
            jdbcTemplate.execute(ddl.replaceFirst("CREATE TABLE", "CREATE TEMPORARY TABLE"));
            try {
                jdbcTemplate.execute(seed);
                jdbcTemplate.execute(studioMigration);
                return objectMapper.valueToTree(service.get());
            } finally {
                jdbcTemplate.execute("DROP TEMPORARY TABLE site_setting");
            }
        });
        assertNotNull(body);
        assertSettingsShape(body);
        assertEquals(0, body.path("revision").asLong(), "initial revision");
        assertEquals("个人博客", body.path("name").asText());
        assertEquals("", body.path("logo").asText());
        assertEquals("", body.path("avatar").asText());
        assertEquals("愿每一次到站，都有故事可写。", body.path("signature").asText());
        assertEquals(0, body.path("backgrounds").size());
        assertEquals("#9381C9", body.path("accent").asText());
        assertEquals("system", body.path("font").asText());
        assertEquals(80, body.path("opacity").asInt());
        assertEquals(16, body.path("blur").asInt());
        assertTrue(body.path("motion").asBoolean());
        assertTrue(body.path("particles").asBoolean());
        assertEquals(List.of("home", "articles", "categories", "tags", "archives"),
                textList(body.path("navigation")));
        assertEquals(List.of("latest", "categories", "archives"), textList(body.path("modules")));
        assertEquals(0, body.path("socials").size());
        assertEquals("", body.path("footer").asText());
        assertTrue(body.path("player").path("enabled").asBoolean());
        assertEquals(50, body.path("player").path("volume").asInt());
        assertEquals(2, body.path("player").size());
        assertEquals("", body.path("seo").path("title").asText());
        assertEquals("", body.path("seo").path("description").asText());
        assertEquals(2, body.path("seo").size());
        assertEquals("", body.path("announcement").asText());

    }

    @Test
    void saveIncrementsRevisionPersistsAndRejectsStaleRevision() throws Exception {
        JsonNode before = currentSettings();
        long revision = before.path("revision").asLong();
        ObjectNode payload = editablePayload(before);
        payload.set("studio", objectMapper.readTree("""
                {"title":"我的主页","button":"笔记","url":"/d/notes","theme":"time","sparkle":false,
                 "size":20,"width":720,"leading":200,"progress":true,"numbers":false,"nav":["home","notes"]}
                """));
        payload.put("name", "  新站点  ");
        payload.put("signature", "新的签名");
        payload.put("accent", "#123456");
        payload.put("font", "serif");
        payload.put("opacity", 55);
        payload.put("blur", 8);
        payload.put("motion", false);
        payload.put("particles", false);
        payload.set("navigation", objectMapper.readTree("[\"home\",\"guestbook\",\"articles\"]"));
        payload.set("modules", objectMapper.readTree("[\"collections\",\"latest\"]"));
        payload.set("socials", objectMapper.readTree(
                "[{\"label\":\"  GitHub  \",\"url\":\"https://github.com/example\"}]"));
        payload.put("footer", "版权页脚");
        payload.set("player", objectMapper.readTree("{\"enabled\":false,\"volume\":30}"));
        payload.set("seo", objectMapper.readTree("{\"title\":\"SEO 标题\",\"description\":\"SEO 描述\"}"));
        payload.put("announcement", "站点公告");

        ResponseEntity<JsonNode> savedResponse = putSettings(payload, adminToken);
        assertEquals(200, savedResponse.getStatusCode().value(), "save settings status");
        JsonNode saved = savedResponse.getBody();
        assertNotNull(saved);
        assertSettingsShape(saved);
        assertEquals(revision + 1, saved.path("revision").asLong(), "revision incremented");
        assertEquals("新站点", saved.path("name").asText(), "name trimmed");
        assertEquals("新的签名", saved.path("signature").asText());
        assertEquals("#123456", saved.path("accent").asText());
        assertEquals("serif", saved.path("font").asText());
        assertEquals(55, saved.path("opacity").asInt());
        assertEquals(8, saved.path("blur").asInt());
        assertFalse(saved.path("motion").asBoolean());
        assertFalse(saved.path("particles").asBoolean());
        assertEquals(payload.get("studio"), currentSettings().get("studio"));
        assertEquals(List.of("home", "guestbook", "articles"), textList(saved.path("navigation")));
        assertEquals(List.of("collections", "latest"), textList(saved.path("modules")));
        assertEquals(1, saved.path("socials").size());
        assertEquals("GitHub", saved.path("socials").get(0).path("label").asText());
        assertEquals("https://github.com/example", saved.path("socials").get(0).path("url").asText());
        assertEquals("版权页脚", saved.path("footer").asText());
        assertFalse(saved.path("player").path("enabled").asBoolean());
        assertEquals(30, saved.path("player").path("volume").asInt());
        assertEquals("SEO 标题", saved.path("seo").path("title").asText());
        assertEquals("SEO 描述", saved.path("seo").path("description").asText());
        assertEquals("站点公告", saved.path("announcement").asText());

        assertEquals(saved, currentSettings(), "public GET reflects saved settings");
        assertEquals(saved, getJson(ADMIN_SETTINGS, adminToken).getBody(), "admin GET reflects saved settings");
        assertEquals(revision + 1, jdbcTemplate.queryForObject(
                "SELECT revision FROM site_setting WHERE id = 1", Long.class), "revision persisted");

        // Saving again with the previous revision must conflict and leave the row untouched.
        ResponseEntity<JsonNode> stale = putSettings(payload, adminToken);
        assertError(stale, 409, "SETTINGS_CONFLICT");
        assertEquals("配置已被其他人修改，请刷新后重试", stale.getBody().path("message").asText());

        ObjectNode zh = payload.deepCopy();
        zh.put("name", "冲突不应保存");
        ResponseEntity<JsonNode> staleZh = putSettings(zh, adminToken);
        assertError(staleZh, 409, "SETTINGS_CONFLICT");
        assertEquals("配置已被其他人修改，请刷新后重试", staleZh.getBody().path("message").asText());
        ResponseEntity<JsonNode> staleEn = putSettingsWithLanguage(zh, adminToken, "en");
        assertError(staleEn, 409, "SETTINGS_CONFLICT");
        assertEquals("Settings were changed by another request; refresh and try again",
                staleEn.getBody().path("message").asText());
        ResponseEntity<JsonNode> staleJa = putSettingsWithLanguage(zh, adminToken, "ja");
        assertError(staleJa, 409, "SETTINGS_CONFLICT");
        assertEquals("設定が他のリクエストで変更されました。更新してから再試行してください",
                staleJa.getBody().path("message").asText());
        assertEquals("新站点", currentSettings().path("name").asText(), "conflict does not overwrite");
        assertEquals(revision + 1, currentSettings().path("revision").asLong(), "conflict keeps revision");

        // Using the current revision succeeds again.
        ObjectNode next = editablePayload(currentSettings());
        next.put("name", "二次保存");
        JsonNode second = putSettingsOk(next);
        assertEquals(revision + 2, second.path("revision").asLong());
        assertEquals("二次保存", currentSettings().path("name").asText());
    }

    @Test
    void permissionsAreEnforcedForAdminSettings() {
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
        JsonNode baseline = currentSettings();
        long revision = baseline.path("revision").asLong();
        ObjectNode payload = editablePayload(baseline);

        assertEquals(200, getJson(PUBLIC_SETTINGS, null).getStatusCode().value(), "public GET allowed");
        assertError(getJson(ADMIN_SETTINGS, null), 401, "UNAUTHORIZED");
        assertError(getJson(ADMIN_SETTINGS, "not-a-jwt"), 401, "UNAUTHORIZED");
        assertError(getJson(ADMIN_SETTINGS, expiredAdminToken), 401, "UNAUTHORIZED");
        assertError(getJson(ADMIN_SETTINGS, userToken), 403, "FORBIDDEN");
        assertError(putSettings(payload, null), 401, "UNAUTHORIZED");
        assertError(putSettings(payload, "not-a-jwt"), 401, "UNAUTHORIZED");
        assertError(putSettings(payload, expiredAdminToken), 401, "UNAUTHORIZED");
        assertError(putSettings(payload, userToken), 403, "FORBIDDEN");
        assertEquals(revision, currentSettings().path("revision").asLong(), "no unauthorized save persisted");
    }

    @Test
    void requestValidationRejectsUnknownFieldsOutOfRangeAndInvalidUrls() throws Exception {
        JsonNode baseline = currentSettings();
        long revision = baseline.path("revision").asLong();

        // Query parameters and media types.
        assertError(getJson(PUBLIC_SETTINGS + "?foo=1", null), 400, "VALIDATION_ERROR");
        assertError(getJson(ADMIN_SETTINGS + "?page=1", adminToken), 400, "VALIDATION_ERROR");
        assertError(putJson(ADMIN_SETTINGS + "?x=1", editablePayload(baseline), adminToken),
                400, "VALIDATION_ERROR");
        assertError(putRaw(ADMIN_SETTINGS, "not-json", MediaType.TEXT_PLAIN, adminToken),
                415, "UNSUPPORTED_MEDIA_TYPE");
        assertError(putRaw(ADMIN_SETTINGS, "{broken", MediaType.APPLICATION_JSON, adminToken),
                400, "VALIDATION_ERROR");

        List<ObjectNode> invalidPayloads = new ArrayList<>();

        ObjectNode unknown = editablePayload(baseline);
        unknown.put("password", "secret");
        invalidPayloads.add(unknown);

        ObjectNode missing = editablePayload(baseline);
        missing.remove("seo");
        invalidPayloads.add(missing);

        ObjectNode badTypes = editablePayload(baseline);
        badTypes.put("opacity", "80");
        invalidPayloads.add(badTypes);

        ObjectNode badBoolean = editablePayload(baseline);
        badBoolean.put("motion", "true");
        invalidPayloads.add(badBoolean);

        ObjectNode badRevision = editablePayload(baseline);
        // Negative/out-of-range revision values are validation errors.
        badRevision.put("revision", -1);
        invalidPayloads.add(badRevision);

        for (int[] pair : new int[][]{{39, 0}, {101, 0}, {80, -1}, {80, 33}}) {
            ObjectNode range = editablePayload(baseline);
            range.put("opacity", pair[0]);
            range.put("blur", pair[1]);
            invalidPayloads.add(range);
        }

        ObjectNode blankName = editablePayload(baseline);
        blankName.put("name", "   ");
        invalidPayloads.add(blankName);

        ObjectNode longName = editablePayload(baseline);
        longName.put("name", "字".repeat(41));
        invalidPayloads.add(longName);

        ObjectNode longAnnouncement = editablePayload(baseline);
        longAnnouncement.put("announcement", "a".repeat(501));
        invalidPayloads.add(longAnnouncement);

        ObjectNode badAccent = editablePayload(baseline);
        badAccent.put("accent", "#GGGGGG");
        invalidPayloads.add(badAccent);

        ObjectNode badFont = editablePayload(baseline);
        badFont.put("font", "mono");
        invalidPayloads.add(badFont);

        ObjectNode navMissingHome = editablePayload(baseline);
        navMissingHome.set("navigation", objectMapper.readTree("[\"articles\",\"tags\"]"));
        invalidPayloads.add(navMissingHome);

        ObjectNode navDuplicate = editablePayload(baseline);
        navDuplicate.set("navigation", objectMapper.readTree("[\"home\",\"home\"]"));
        invalidPayloads.add(navDuplicate);

        ObjectNode navUnknown = editablePayload(baseline);
        navUnknown.set("navigation", objectMapper.readTree("[\"home\",\"contact\"]"));
        invalidPayloads.add(navUnknown);

        ObjectNode moduleDuplicate = editablePayload(baseline);
        moduleDuplicate.set("modules", objectMapper.readTree("[\"latest\",\"latest\"]"));
        invalidPayloads.add(moduleDuplicate);

        ObjectNode moduleUnknown = editablePayload(baseline);
        moduleUnknown.set("modules", objectMapper.readTree("[\"gallery\"]"));
        invalidPayloads.add(moduleUnknown);

        ObjectNode unknownBackground = editablePayload(baseline);
        ((ObjectNode) unknownBackground.get("backgrounds")).put("sidebar", "");
        invalidPayloads.add(unknownBackground);

        ObjectNode nonexistentMedia = editablePayload(baseline);
        nonexistentMedia.put("logo", MISSING_MEDIA_URL);
        invalidPayloads.add(nonexistentMedia);

        ObjectNode malformedMedia = editablePayload(baseline);
        malformedMedia.put("avatar", "/api/v1/media/ABCDEF");
        invalidPayloads.add(malformedMedia);

        ObjectNode externalLogo = editablePayload(baseline);
        externalLogo.put("logo", "https://example.com/logo.png");
        invalidPayloads.add(externalLogo);

        ObjectNode nonexistentBackground = editablePayload(baseline);
        ((ObjectNode) nonexistentBackground.get("backgrounds")).put("home", MISSING_MEDIA_URL);
        invalidPayloads.add(nonexistentBackground);

        ObjectNode externalBackground = editablePayload(baseline);
        ((ObjectNode) externalBackground.get("backgrounds")).put("articleDetail", "https://example.com/a.jpg");
        invalidPayloads.add(externalBackground);

        for (String badUrl : List.of("http://example.com", "javascript:alert(1)",
                "https://user:pass@example.com", "https://user@example.com",
                "/relative/path", "https://example.com/" + "a".repeat(481))) {
            ObjectNode socialBad = editablePayload(baseline);
            socialBad.set("socials", objectMapper.readTree(objectMapper.writeValueAsString(
                    List.of(Map.of("label", "Link", "url", badUrl)))));
            invalidPayloads.add(socialBad);
        }

        ObjectNode tooManySocials = editablePayload(baseline);
        ArrayNode socials = objectMapper.createArrayNode();
        for (int i = 0; i < 11; i++) {
            socials.addObject().put("label", "L" + i).put("url", "https://example.com/" + i);
        }
        tooManySocials.set("socials", socials);
        invalidPayloads.add(tooManySocials);

        ObjectNode badVolume = editablePayload(baseline);
        badVolume.set("player", objectMapper.readTree("{\"enabled\":true,\"volume\":101}"));
        invalidPayloads.add(badVolume);

        ObjectNode seoTooLong = editablePayload(baseline);
        seoTooLong.set("seo", objectMapper.readTree("{\"title\":\"" + "t".repeat(101)
                + "\",\"description\":\"\"}"));
        invalidPayloads.add(seoTooLong);

        for (int i = 0; i < invalidPayloads.size(); i++) {
            ResponseEntity<JsonNode> response = putSettings(invalidPayloads.get(i), adminToken);
            assertError(response, 400, "VALIDATION_ERROR");
        }
        assertEquals(revision, currentSettings().path("revision").asLong(), "rejected inputs never persist");
    }

    @Test
    void settingsMediaReferencesProtectDeletionUntilRemoved() {
        ResponseEntity<JsonNode> logo = uploadPng(uniqueName("settings-logo.png"), 2, 2);
        ResponseEntity<JsonNode> avatar = uploadPng(uniqueName("settings-avatar.png"), 2, 2);
        ResponseEntity<JsonNode> background = uploadPng(uniqueName("settings-bg.png"), 2, 2);
        assertEquals(201, logo.getStatusCode().value());
        assertEquals(201, avatar.getStatusCode().value());
        assertEquals(201, background.getStatusCode().value());
        String logoId = logo.getBody().path("id").asText();
        String avatarId = avatar.getBody().path("id").asText();
        String backgroundId = background.getBody().path("id").asText();
        String logoUrl = logo.getBody().path("url").asText();
        String avatarUrl = avatar.getBody().path("url").asText();
        String backgroundUrl = background.getBody().path("url").asText();
        String logoKey = keyFromUrl(logoUrl);
        String avatarKey = keyFromUrl(avatarUrl);
        String backgroundKey = keyFromUrl(backgroundUrl);

        JsonNode before = currentSettings();
        ObjectNode payload = editablePayload(before);
        payload.put("logo", logoUrl);
        payload.put("avatar", avatarUrl);
        ((ObjectNode) payload.get("backgrounds")).put("home", backgroundUrl);
        ((ObjectNode) payload.get("backgrounds")).put("articleDetail", "");
        JsonNode saved = putSettingsOk(payload);
        assertEquals(before.path("revision").asLong() + 1, saved.path("revision").asLong());

        // Every reference position blocks deletion.
        assertError(deleteJson(ADMIN_MEDIA + "/" + logoId, adminToken), 409, "MEDIA_IN_USE");
        assertError(deleteJson(ADMIN_MEDIA + "/" + avatarId, adminToken), 409, "MEDIA_IN_USE");
        assertError(deleteJson(ADMIN_MEDIA + "/" + backgroundId, adminToken), 409, "MEDIA_IN_USE");
        assertEquals(200, getMediaBytes(logoUrl).getStatusCode().value(), "logo still public");
        assertEquals(200, getMediaBytes(avatarUrl).getStatusCode().value(), "avatar still public");
        assertEquals(200, getMediaBytes(backgroundUrl).getStatusCode().value(), "background still public");

        // Clearing the references releases the media for deletion.
        ObjectNode clearing = editablePayload(currentSettings());
        clearing.put("logo", "");
        clearing.put("avatar", "");
        clearing.set("backgrounds", objectMapper.createObjectNode());
        putSettingsOk(clearing);

        assertEquals(204, deleteJson(ADMIN_MEDIA + "/" + logoId, adminToken).getStatusCode().value());
        assertEquals(204, deleteJson(ADMIN_MEDIA + "/" + avatarId, adminToken).getStatusCode().value());
        assertEquals(204, deleteJson(ADMIN_MEDIA + "/" + backgroundId, adminToken).getStatusCode().value());
        assertEquals(404, getJson(PUBLIC_MEDIA + "/" + logoKey, null).getStatusCode().value());
        assertEquals(404, getJson(PUBLIC_MEDIA + "/" + avatarKey, null).getStatusCode().value());
        assertEquals(404, getJson(PUBLIC_MEDIA + "/" + backgroundKey, null).getStatusCode().value());
        assertEquals(null, storageService.get(logoKey));
        assertEquals(null, storageService.get(avatarKey));
        assertEquals(null, storageService.get(backgroundKey));
    }

    @Test
    void concurrentSavesWithSameRevisionOnlyOneSucceeds() throws Exception {
        JsonNode baseline = currentSettings();
        ObjectNode first = editablePayload(baseline);
        first.put("name", "并发甲");
        ObjectNode second = editablePayload(baseline);
        second.put("name", "并发乙");

        ExecutorService pool = Executors.newFixedThreadPool(2);
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try {
            Future<ResponseEntity<JsonNode>> f1 = pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return putSettings(first, adminToken);
            });
            Future<ResponseEntity<JsonNode>> f2 = pool.submit(() -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return putSettings(second, adminToken);
            });
            assertTrue(ready.await(5, TimeUnit.SECONDS), "both save threads ready");
            start.countDown();
            ResponseEntity<JsonNode> r1 = f1.get(30, TimeUnit.SECONDS);
            ResponseEntity<JsonNode> r2 = f2.get(30, TimeUnit.SECONDS);

            List<Integer> statuses = List.of(r1.getStatusCode().value(), r2.getStatusCode().value());
            assertEquals(1, statuses.stream().filter(s -> s == 200).count(), "exactly one save succeeds");
            assertEquals(1, statuses.stream().filter(s -> s == 409).count(), "exactly one save conflicts");
            JsonNode finalSettings = currentSettings();
            assertEquals(baseline.path("revision").asLong() + 1, finalSettings.path("revision").asLong());
            assertTrue(List.of("并发甲", "并发乙").contains(finalSettings.path("name").asText()));
        } finally {
            pool.shutdownNow();
        }
    }

    private ResponseEntity<JsonNode> putRaw(String path, String body, MediaType mediaType, String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(mediaType);
        if (token != null) {
            headers.setBearerAuth(token);
        }
        return rest.exchange(URI.create(rootUri() + path), HttpMethod.PUT,
                new HttpEntity<>(body, headers), JsonNode.class);
    }
}
