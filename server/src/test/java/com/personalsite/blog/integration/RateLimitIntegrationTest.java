package com.personalsite.blog.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.personalsite.blog.support.LocalTestEnvironment;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.ContextConfiguration;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Uses a small limit and a short window so the test is deterministic and repeatable.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "app.auth.rate-limit.max-attempts=3",
                "app.auth.rate-limit.window=PT2S"
        })
@ContextConfiguration(initializers = LocalTestEnvironment.Initializer.class)
class RateLimitIntegrationTest {

    private static final String LOGIN_PATH = "/api/v1/admin/auth/login";

    @Autowired
    private TestRestTemplate rest;

    @Test
    void loginIsRateLimitedPerSourceAndIgnoresForwardedHeaders() throws Exception {
        String username = LocalTestEnvironment.required("ADMIN_USERNAME");
        String password = LocalTestEnvironment.required("ADMIN_PASSWORD");

        // Attempt 1: valid login, counted against the source.
        ResponseEntity<JsonNode> first = login(Map.of("username", username, "password", password),
                "203.0.113.10");
        assertEquals(200, first.getStatusCode().value(), "first login status");

        // Attempt 2: wrong password.
        ResponseEntity<JsonNode> second = login(Map.of("username", username, "password", "wrong-password-rate-limit"),
                "203.0.113.11");
        assertEquals(401, second.getStatusCode().value(), "second login status");
        assertEquals("INVALID_CREDENTIALS", second.getBody().path("code").asText(), "second login code");

        // Attempt 3: validation error still counts as an attempt.
        ResponseEntity<JsonNode> third = login(Map.of(), "203.0.113.12");
        assertEquals(400, third.getStatusCode().value(), "third login status");
        assertEquals("VALIDATION_ERROR", third.getBody().path("code").asText(), "third login code");

        // Attempt 4: even correct credentials are rejected, despite spoofed forwarding headers.
        ResponseEntity<JsonNode> limited = login(Map.of("username", username, "password", password),
                "198.51.100.13");
        assertEquals(429, limited.getStatusCode().value(), "rate limited status");
        JsonNode limitedBody = limited.getBody();
        assertNotNull(limitedBody, "rate limited body");
        assertEquals(3, limitedBody.size(), "error field count");
        assertEquals("RATE_LIMITED", limitedBody.path("code").asText(), "rate limited code");
        assertFalse(limitedBody.path("message").asText().isBlank(), "rate limited message present");
        String headerRequestId = limited.getHeaders().getFirst("X-Request-Id");
        assertNotNull(headerRequestId, "request id header");
        assertEquals(headerRequestId, limitedBody.path("requestId").asText(), "request id matches header");
        String retryAfter = limited.getHeaders().getFirst("Retry-After");
        assertNotNull(retryAfter, "Retry-After header present");
        long retrySeconds = Long.parseLong(retryAfter);
        assertTrue(retrySeconds >= 1 && retrySeconds <= 2, "Retry-After within window");

        // Attempt 5: still limited.
        ResponseEntity<JsonNode> stillLimited = login(Map.of("username", username, "password", "another-wrong"),
                "198.51.100.14");
        assertEquals(429, stillLimited.getStatusCode().value(), "still rate limited");
        assertEquals("RATE_LIMITED", stillLimited.getBody().path("code").asText(), "still rate limited code");

        // Window expires: the same source can log in again (repeatable test).
        Thread.sleep(2300L);
        ResponseEntity<JsonNode> afterWindow = login(Map.of("username", username, "password", password),
                "198.51.100.15");
        assertEquals(200, afterWindow.getStatusCode().value(), "login allowed after window resets");
        assertFalse(afterWindow.getBody().path("accessToken").asText().isBlank(), "token present after reset");
    }

    private ResponseEntity<JsonNode> login(Object body, String forwardedFor) {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        headers.set("X-Forwarded-For", forwardedFor);
        headers.set("Forwarded", "for=" + forwardedFor);
        return rest.exchange(LOGIN_PATH, HttpMethod.POST, new HttpEntity<>(body, headers), JsonNode.class);
    }
}
