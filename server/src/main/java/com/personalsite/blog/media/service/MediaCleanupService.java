package com.personalsite.blog.media.service;

import com.personalsite.blog.media.mapper.MediaCleanupMapper;
import com.personalsite.blog.media.storage.StorageService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Deletes stored media objects only after the metadata deletion transaction has committed.
 *
 * The cleanup intent is persisted in the same transaction as the metadata delete. If the
 * physical delete fails after commit (or the process dies before it runs), the task row stays in
 * {@code media_cleanup_task} with an attempt counter and error type so it can be retried on
 * startup or via {@link #retryPending()}.
 */
@Service
public class MediaCleanupService {

    private static final Logger log = LoggerFactory.getLogger(MediaCleanupService.class);
    private static final int RETRY_BATCH_SIZE = 1000;
    private static final int MAX_ERROR_CHARS = 255;

    private final MediaCleanupMapper cleanupMapper;
    private final StorageService storageService;
    private final TransactionTemplate newTransaction;

    public MediaCleanupService(MediaCleanupMapper cleanupMapper, StorageService storageService,
                               PlatformTransactionManager transactionManager) {
        this.cleanupMapper = cleanupMapper;
        this.storageService = storageService;
        this.newTransaction = new TransactionTemplate(transactionManager);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    /**
     * Must be called inside the metadata deletion transaction (joins the current transaction).
     */
    public void enqueue(String storageKey, LocalDateTime now) {
        cleanupMapper.insertTask(storageKey, now);
    }

    /**
     * Runs after the metadata deletion transaction committed. Never throws: failures are
     * recorded on the durable task row for later retry.
     */
    public void cleanupAfterCommit(String storageKey) {
        try {
            storageService.delete(storageKey);
        } catch (RuntimeException ex) {
            log.error("media cleanup delete failed key={} error={}", storageKey, ex.getClass().getSimpleName());
            recordFailure(storageKey, ex);
            return;
        }
        try {
            deleteTaskInNewTransaction(storageKey);
        } catch (RuntimeException ex) {
            // The object is gone; the leftover task will be resolved by the next retry.
            log.error("media cleanup task removal failed key={} error={}", storageKey,
                    ex.getClass().getSimpleName());
        }
    }

    /**
     * Best-effort retry of pending cleanup tasks (also run once at application startup to
     * recover tasks left by a crash or a previous storage failure).
     *
     * @return number of tasks whose stored object was removed and task row cleared
     */
    public int retryPending() {
        List<String> keys;
        try {
            keys = cleanupMapper.selectPendingKeys(RETRY_BATCH_SIZE);
        } catch (RuntimeException ex) {
            log.error("media cleanup retry query failed error={}", ex.getClass().getSimpleName());
            return 0;
        }
        if (keys == null || keys.isEmpty()) {
            return 0;
        }
        int cleaned = 0;
        for (String key : keys) {
            try {
                storageService.delete(key);
            } catch (RuntimeException ex) {
                log.error("media cleanup retry delete failed key={} error={}", key, ex.getClass().getSimpleName());
                recordFailure(key, ex);
                continue;
            }
            try {
                deleteTaskInNewTransaction(key);
                cleaned++;
            } catch (RuntimeException ex) {
                log.error("media cleanup retry task removal failed key={} error={}", key,
                        ex.getClass().getSimpleName());
            }
        }
        return cleaned;
    }

    private void deleteTaskInNewTransaction(String storageKey) {
        newTransaction.executeWithoutResult(status -> cleanupMapper.deleteTask(storageKey));
    }

    private void recordFailure(String storageKey, RuntimeException ex) {
        String rawType = ex.getClass().getSimpleName();
        String errorType = rawType.length() > MAX_ERROR_CHARS ? rawType.substring(0, MAX_ERROR_CHARS) : rawType;
        try {
            newTransaction.executeWithoutResult(status ->
                    cleanupMapper.recordFailure(storageKey, errorType, nowUtc()));
        } catch (RuntimeException recordEx) {
            log.error("media cleanup failure record failed key={} error={}", storageKey,
                    recordEx.getClass().getSimpleName());
        }
    }

    private static LocalDateTime nowUtc() {
        return LocalDateTime.now(Clock.systemUTC()).truncatedTo(ChronoUnit.MILLIS);
    }
}
