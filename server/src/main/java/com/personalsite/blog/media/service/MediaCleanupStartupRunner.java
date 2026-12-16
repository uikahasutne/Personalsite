package com.personalsite.blog.media.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

/**
 * Recovers durable media cleanup tasks left behind by a crash or a failed post-commit delete.
 * Never blocks application startup when storage is unavailable; the task rows stay for later.
 */
@Component
public class MediaCleanupStartupRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(MediaCleanupStartupRunner.class);

    private final MediaCleanupService cleanupService;

    public MediaCleanupStartupRunner(MediaCleanupService cleanupService) {
        this.cleanupService = cleanupService;
    }

    @Override
    public void run(ApplicationArguments args) {
        try {
            int cleaned = cleanupService.retryPending();
            if (cleaned > 0) {
                log.info("media cleanup recovered pending tasks={}", cleaned);
            }
        } catch (RuntimeException ex) {
            log.error("media cleanup startup recovery failed error={}", ex.getClass().getSimpleName());
        }
    }
}
