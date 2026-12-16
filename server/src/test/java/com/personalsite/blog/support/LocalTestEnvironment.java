package com.personalsite.blog.support;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.env.MapPropertySource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Loads the git-ignored .local/test.env file for the test process only. Each non-comment line is
 * split on its first '=' and injected as a Spring property source. Values are never printed.
 */
public final class LocalTestEnvironment {

    public static final List<String> REQUIRED_KEYS = List.of(
            "DB_URL", "DB_USER", "DB_PASSWORD", "JWT_SECRET", "ADMIN_USERNAME", "ADMIN_PASSWORD");

    private static volatile Map<String, String> cached;

    private LocalTestEnvironment() {
    }

    public static Map<String, String> load() {
        Map<String, String> existing = cached;
        if (existing != null) {
            return existing;
        }
        synchronized (LocalTestEnvironment.class) {
            if (cached != null) {
                return cached;
            }
            Path file = locate();
            Map<String, String> parsed = new LinkedHashMap<>();
            try {
                for (String raw : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                    String line = raw.replace("\uFEFF", "");
                    if (line.isBlank() || line.stripLeading().startsWith("#")) {
                        continue;
                    }
                    int separator = line.indexOf('=');
                    if (separator <= 0) {
                        continue;
                    }
                    String key = line.substring(0, separator).trim();
                    String value = line.substring(separator + 1).trim();
                    parsed.put(key, value);
                }
            } catch (IOException ex) {
                throw new IllegalStateException("Unable to read .local/test.env (" + ex.getClass().getSimpleName() + ")");
            }
            List<String> missing = REQUIRED_KEYS.stream()
                    .filter(key -> !parsed.containsKey(key) || parsed.get(key).isBlank())
                    .toList();
            if (!missing.isEmpty()) {
                throw new IllegalStateException("Missing keys in .local/test.env: " + String.join(", ", missing));
            }
            Map<String, String> required = new LinkedHashMap<>();
            for (String key : REQUIRED_KEYS) {
                required.put(key, parsed.get(key));
            }
            cached = Collections.unmodifiableMap(required);
            return cached;
        }
    }

    public static String required(String key) {
        return load().get(key);
    }

    private static Path locate() {
        Path start = Paths.get("").toAbsolutePath();
        Path dir = start;
        for (int depth = 0; depth < 8 && dir != null; depth++) {
            Path candidate = dir.resolve(".local").resolve("test.env");
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
            dir = dir.getParent();
        }
        throw new IllegalStateException("Cannot locate .local/test.env from " + start);
    }

    public static final class Initializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

        @Override
        public void initialize(ConfigurableApplicationContext applicationContext) {
            Map<String, Object> properties = new LinkedHashMap<>(load());
            applicationContext.getEnvironment().getPropertySources()
                    .addFirst(new MapPropertySource("localTestEnvironment", properties));
        }
    }
}
