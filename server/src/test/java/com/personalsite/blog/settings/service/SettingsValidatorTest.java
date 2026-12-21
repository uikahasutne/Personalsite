package com.personalsite.blog.settings.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.personalsite.blog.common.error.ApiException;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SettingsValidatorTest {

    private static final ObjectMapper JSON = new ObjectMapper();
    private static final String MEDIA_KEY_A = "0123456789abcdef0123456789abcdef";
    private static final String MEDIA_KEY_B = "fedcba9876543210fedcba9876543210";

    private static final String VALID = """
            {
              "revision": 0, "name": "个人博客", "logo": "", "avatar": "",
              "signature": "愿每一次到站，都有故事可写。", "backgrounds": {},
              "accent": "#9381C9", "font": "system", "opacity": 80, "blur": 16,
              "motion": true, "particles": true,
              "navigation": ["home","articles","categories","tags","archives"],
              "modules": ["latest","categories","archives"],
              "socials": [], "footer": "", "player": {"enabled":true,"volume":50},
              "seo": {"title":"","description":""}, "announcement": ""
            }
            """;

    @Test
    void acceptsCompleteValidObjectAndCollectsMediaKeys() throws Exception {
        ObjectNode root = valid();
        root.put("name", "  我的站点  ");
        root.put("logo", "/api/v1/media/" + MEDIA_KEY_A);
        root.put("avatar", "/api/v1/media/" + MEDIA_KEY_B);
        ((ObjectNode) root.get("backgrounds")).put("home", "/api/v1/media/" + MEDIA_KEY_A);
        ((ObjectNode) root.get("backgrounds")).put("articleDetail", "/api/v1/media/" + MEDIA_KEY_B);
        root.put("accent", "#aBc123");
        root.put("font", "serif");
        root.put("opacity", 40);
        root.put("blur", 0);
        root.put("motion", false);
        root.put("particles", false);
        root.set("navigation", JSON.readTree("[\"home\",\"guestbook\",\"articles\"]"));
        root.set("modules", JSON.readTree("[\"collections\",\"latest\"]"));
        root.set("socials", JSON.readTree(
                "[{\"label\":\"  GitHub  \",\"url\":\"https://github.com/example?x=1#top\"}]"));
        root.put("footer", "页脚");
        root.set("player", JSON.readTree("{\"enabled\":false,\"volume\":100}"));
        root.set("seo", JSON.readTree("{\"title\":\"标题\",\"description\":\"描述\"}"));
        root.put("announcement", "公告");

        SettingsValidator.ValidatedSettings result = SettingsValidator.validate(root);

        assertEquals(0, result.revision());
        assertEquals("我的站点", result.name());
        assertEquals("/api/v1/media/" + MEDIA_KEY_A, result.logo());
        assertEquals("/api/v1/media/" + MEDIA_KEY_B, result.avatar());
        assertEquals(2, result.backgrounds().size());
        assertEquals("#aBc123", result.accent());
        assertEquals("serif", result.font());
        assertEquals(40, result.opacity());
        assertEquals(0, result.blur());
        assertEquals(false, result.motion());
        assertEquals(false, result.particles());
        assertEquals(List.of("home", "guestbook", "articles"), result.navigation());
        assertEquals(List.of("collections", "latest"), result.modules());
        assertEquals("GitHub", result.socials().get(0).label());
        assertEquals(false, result.player().enabled());
        assertEquals(100, result.player().volume());
        assertEquals(java.util.Set.of(MEDIA_KEY_A, MEDIA_KEY_B), result.referencedMediaKeys());
    }

    @Test
    void acceptsEmptyModulesAndOptionalBackgrounds() throws Exception {
        ObjectNode root = valid();
        root.set("modules", JSON.createArrayNode());
        ((ObjectNode) root.get("backgrounds")).put("about", "");
        SettingsValidator.ValidatedSettings result = SettingsValidator.validate(root);
        assertTrue(result.modules().isEmpty());
        assertEquals("", result.backgrounds().get("about"));
    }

    @Test
    void rejectsUnknownAndMissingFieldsAtEveryLevel() throws Exception {
        ObjectNode extra = valid();
        extra.put("password", "secret");
        assertInvalid(extra);

        ObjectNode missing = valid();
        missing.remove("announcement");
        assertInvalid(missing);

        ObjectNode missingPlayer = valid();
        missingPlayer.remove("player");
        assertInvalid(missingPlayer);

        ObjectNode playerExtra = valid();
        ((ObjectNode) playerExtra.get("player")).put("autoplay", true);
        assertInvalid(playerExtra);

        ObjectNode seoExtra = valid();
        ((ObjectNode) seoExtra.get("seo")).put("keywords", "x");
        assertInvalid(seoExtra);

        ObjectNode socialExtra = valid();
        socialExtra.set("socials", JSON.readTree("[{\"label\":\"A\",\"url\":\"https://a.example\",\"icon\":\"x\"}]"));
        assertInvalid(socialExtra);

        ObjectNode socialMissing = valid();
        socialMissing.set("socials", JSON.readTree("[{\"label\":\"A\"}]"));
        assertInvalid(socialMissing);

        assertInvalid(JSON.createArrayNode());
        assertInvalid(JSON.createObjectNode());
        assertThrows(ApiException.class, () -> SettingsValidator.validate(null));
    }

    @Test
    void rejectsInvalidTypesAndRangeViolations() throws Exception {
        ObjectNode root;

        root = valid(); root.put("revision", -1); assertInvalid(root);
        root = valid(); root.put("revision", 1.5); assertInvalid(root);
        root = valid(); root.put("revision", "0"); assertInvalid(root);
        root = valid(); root.put("name", "   "); assertInvalid(root);
        root = valid(); root.put("name", "字".repeat(41)); assertInvalid(root);
        root = valid(); root.put("name", 123); assertInvalid(root);
        root = valid(); root.put("signature", "x".repeat(201)); assertInvalid(root);
        root = valid(); root.put("footer", "x".repeat(201)); assertInvalid(root);
        root = valid(); root.put("announcement", "x".repeat(501)); assertInvalid(root);
        root = valid(); root.put("accent", "9381C9"); assertInvalid(root);
        root = valid(); root.put("accent", "#9381CG"); assertInvalid(root);
        root = valid(); root.put("font", "mono"); assertInvalid(root);
        root = valid(); root.put("opacity", 39); assertInvalid(root);
        root = valid(); root.put("opacity", 101); assertInvalid(root);
        root = valid(); root.put("opacity", 80.5); assertInvalid(root);
        root = valid(); root.put("opacity", "80"); assertInvalid(root);
        root = valid(); root.put("blur", -1); assertInvalid(root);
        root = valid(); root.put("blur", 33); assertInvalid(root);
        root = valid(); root.put("motion", "true"); assertInvalid(root);
        root = valid(); root.put("particles", 1); assertInvalid(root);
        root = valid(); root.set("player", JSON.readTree("{\"enabled\":true,\"volume\":101}")); assertInvalid(root);
        root = valid(); root.set("player", JSON.readTree("{\"enabled\":true,\"volume\":-1}")); assertInvalid(root);
        root = valid(); root.set("player", JSON.readTree("{\"enabled\":1,\"volume\":50}")); assertInvalid(root);
        root = valid(); root.set("seo", JSON.readTree("{\"title\":\"" + "t".repeat(101)
                + "\",\"description\":\"\"}")); assertInvalid(root);
        root = valid(); root.set("seo", JSON.readTree("{\"title\":\"\",\"description\":\""
                + "d".repeat(301) + "\"}")); assertInvalid(root);
    }

    @Test
    void rejectsInvalidNavigationAndModuleLists() throws Exception {
        ObjectNode root;
        root = valid(); root.set("navigation", JSON.readTree("[\"articles\"]")); assertInvalid(root);
        root = valid(); root.set("navigation", JSON.readTree("[\"home\",\"home\"]")); assertInvalid(root);
        root = valid(); root.set("navigation", JSON.readTree("[\"home\",\"unknown\"]")); assertInvalid(root);
        root = valid(); root.set("navigation", JSON.readTree("[\"home\",1]")); assertInvalid(root);
        root = valid(); root.put("navigation", "home"); assertInvalid(root);
        root = valid(); root.set("modules", JSON.readTree("[\"latest\",\"latest\"]")); assertInvalid(root);
        root = valid(); root.set("modules", JSON.readTree("[\"latest\",\"unknown\"]")); assertInvalid(root);
        root = valid(); root.put("modules", "latest"); assertInvalid(root);
    }

    @Test
    void rejectsNonLocalOrMalformedMediaReferences() throws Exception {
        ObjectNode root;
        root = valid(); root.put("logo", "https://cdn.example/logo.png"); assertInvalid(root);
        root = valid(); root.put("logo", "javascript:alert(1)"); assertInvalid(root);
        root = valid(); root.put("logo", "/api/v1/media/" + MEDIA_KEY_A.toUpperCase()); assertInvalid(root);
        root = valid(); root.put("avatar", "/api/v1/media/abc"); assertInvalid(root);
        root = valid(); root.put("logo", " /api/v1/media/" + MEDIA_KEY_A); assertInvalid(root);
        root = valid(); ((ObjectNode) root.get("backgrounds")).put("unknown", ""); assertInvalid(root);
        root = valid(); ((ObjectNode) root.get("backgrounds")).put("home", "https://example.com/a.png");
        assertInvalid(root);
        root = valid(); ((ObjectNode) root.get("backgrounds")).put("home", 123); assertInvalid(root);
        root = valid(); root.put("backgrounds", "{}"); assertInvalid(root);
    }

    @Test
    void rejectsInvalidSocialLinks() throws Exception {
        ObjectNode root;
        root = valid(); root.set("socials", JSON.readTree("[]"));
        ArrayNode tooMany = JSON.createArrayNode();
        for (int i = 0; i < 11; i++) {
            tooMany.addObject().put("label", "S" + i).put("url", "https://example.com/" + i);
        }
        root.set("socials", tooMany); assertInvalid(root);

        for (String badUrl : List.of("http://example.com", "https://user:pass@example.com",
                "https://user@example.com", "https://@example.com", "/relative", "example.com",
                "javascript:alert(1)", "https://", "https://exa mple.com",
                "https://example.com/" + "a".repeat(481))) {
            ObjectNode candidate = valid();
            candidate.set("socials", JSON.readTree(JSON.writeValueAsString(
                    List.of(java.util.Map.of("label", "Link", "url", badUrl)))));
            assertInvalid(candidate, "url '" + badUrl + "'");
        }
        for (String badLabel : List.of("", "   ", "字".repeat(41))) {
            ObjectNode candidate = valid();
            candidate.set("socials", JSON.readTree(JSON.writeValueAsString(
                    List.of(java.util.Map.of("label", badLabel, "url", "https://example.com")))));
            assertInvalid(candidate, "label '" + badLabel + "'");
        }
    }

    @Test
    void validatesStudioLayoutAndNoteWallpaper() throws Exception {
        ObjectNode root = valid();
        ObjectNode studio = (ObjectNode) JSON.readTree("""
                {"nav":["home","notes"],"title":"日记","theme":"system","button":"读笔记",
                 "url":"/d/notes","sparkle":true,"size":18,"width":730,"leading":195,
                 "numbers":true,"progress":false}
                """);
        root.set("studio", studio);
        ((ObjectNode) root.get("backgrounds")).put("notes", "/api/v1/media/" + MEDIA_KEY_A);
        var saved = SettingsValidator.validate(root);
        assertEquals(studio, saved.toView().studio());
        assertEquals(java.util.Set.of(MEDIA_KEY_A), saved.referencedMediaKeys());
        for (String bad : List.of("javascript:alert(1)", "//example.org", "https://a@host.com", "")) {
            studio.put("url", bad);
            assertInvalid(root);
        }
        studio.put("url", "/d");
        studio.put("width", 901);
        assertInvalid(root);
        studio.put("width", 730);
        studio.putArray("nav").add("notes");
        assertInvalid(root);
        studio.putArray("nav").add("home").add("home");
        assertInvalid(root);
    }

    private static ObjectNode valid() throws Exception {
        return (ObjectNode) JSON.readTree(VALID);
    }

    private static void assertInvalid(com.fasterxml.jackson.databind.JsonNode node) {
        assertInvalid(node, "payload");
    }

    private static void assertInvalid(com.fasterxml.jackson.databind.JsonNode node, String hint) {
        ApiException error = assertThrows(ApiException.class, () -> SettingsValidator.validate(node), hint);
        assertEquals("VALIDATION_ERROR", error.getCode(), hint);
        assertEquals(400, error.getStatus().value(), hint);
    }
}
