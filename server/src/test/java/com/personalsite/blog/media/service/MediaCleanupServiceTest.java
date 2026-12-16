package com.personalsite.blog.media.service;

import com.personalsite.blog.media.mapper.MediaCleanupMapper;
import com.personalsite.blog.media.storage.StorageException;
import com.personalsite.blog.media.storage.StorageService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.SimpleTransactionStatus;

import java.time.LocalDateTime;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class MediaCleanupServiceTest {

    private static final String KEY_A = "0123456789abcdef0123456789abcdef";
    private static final String KEY_B = "fedcba9876543210fedcba9876543210";

    private MediaCleanupMapper mapper;
    private StorageService storage;
    private PlatformTransactionManager transactionManager;
    private MediaCleanupService service;

    @BeforeEach
    void setUp() {
        mapper = mock(MediaCleanupMapper.class);
        storage = mock(StorageService.class);
        transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(new SimpleTransactionStatus());
        service = new MediaCleanupService(mapper, storage, transactionManager);
    }

    @Test
    void cleanupTaskRemovalRunsInIndependentRequiresNewTransaction() {
        service.cleanupAfterCommit(KEY_A);

        ArgumentCaptor<TransactionDefinition> definition = ArgumentCaptor.forClass(TransactionDefinition.class);
        verify(transactionManager).getTransaction(definition.capture());
        assertEquals(TransactionDefinition.PROPAGATION_REQUIRES_NEW, definition.getValue().getPropagationBehavior(),
                "task deletion must not join the committed caller transaction");
        verify(transactionManager).commit(any());
        verify(transactionManager, never()).rollback(any());
    }

    @Test
    void failureRecordingRunsInIndependentRequiresNewTransaction() {
        when(storage.delete(KEY_A)).thenThrow(new StorageException("Unable to delete media object"));

        service.cleanupAfterCommit(KEY_A);

        ArgumentCaptor<TransactionDefinition> definition = ArgumentCaptor.forClass(TransactionDefinition.class);
        verify(transactionManager).getTransaction(definition.capture());
        assertEquals(TransactionDefinition.PROPAGATION_REQUIRES_NEW, definition.getValue().getPropagationBehavior(),
                "failure record must not join the committed caller transaction");
        verify(transactionManager).commit(any());
        verify(mapper).recordFailure(eq(KEY_A), eq("StorageException"), any(LocalDateTime.class));
    }

    @Test
    void failedFailureRecordingRollsBackItsOwnTransactionAndIsSwallowed() {
        when(storage.delete(KEY_A)).thenThrow(new StorageException("Unable to delete media object"));
        when(mapper.recordFailure(eq(KEY_A), anyString(), any(LocalDateTime.class)))
                .thenThrow(new RuntimeException("db unavailable"));
        SimpleTransactionStatus status = new SimpleTransactionStatus();
        when(transactionManager.getTransaction(any(TransactionDefinition.class)))
                .thenReturn(status, new SimpleTransactionStatus());

        assertDoesNotThrow(() -> service.cleanupAfterCommit(KEY_A));

        verify(transactionManager).rollback(status);
    }

    @Test
    void enqueueDelegatesToMapperInCurrentTransaction() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 16, 8, 0, 0);
        service.enqueue(KEY_A, now);
        verify(mapper).insertTask(KEY_A, now);
    }

    @Test
    void cleanupAfterCommitDeletesObjectThenTask() {
        service.cleanupAfterCommit(KEY_A);
        verify(storage).delete(KEY_A);
        verify(mapper).deleteTask(KEY_A);
        verify(mapper, never()).recordFailure(anyString(), anyString(), any(LocalDateTime.class));
    }

    @Test
    void cleanupAfterCommitRecordsFailureInsteadOfThrowing() {
        when(storage.delete(KEY_A)).thenThrow(new StorageException("Unable to delete media object"));

        assertDoesNotThrow(() -> service.cleanupAfterCommit(KEY_A));

        verify(mapper).recordFailure(eq(KEY_A), eq("StorageException"), any(LocalDateTime.class));
        verify(mapper, never()).deleteTask(anyString());
    }

    @Test
    void cleanupAfterCommitLogsWhenFailureRecordCannotBeWritten() {
        when(storage.delete(KEY_A)).thenThrow(new StorageException("Unable to delete media object"));
        when(mapper.recordFailure(eq(KEY_A), anyString(), any(LocalDateTime.class)))
                .thenThrow(new RuntimeException("db unavailable"));

        assertDoesNotThrow(() -> service.cleanupAfterCommit(KEY_A));
    }

    @Test
    void retryPendingCleansRecoveredKeysAndKeepsFailedOnes() {
        when(mapper.selectPendingKeys(1000)).thenReturn(List.of(KEY_A, KEY_B));
        doThrow(new StorageException("Unable to delete media object")).when(storage).delete(KEY_B);

        int cleaned = service.retryPending();

        assertEquals(1, cleaned);
        verify(storage).delete(KEY_A);
        verify(storage).delete(KEY_B);
        verify(mapper).deleteTask(KEY_A);
        verify(mapper, never()).deleteTask(KEY_B);
        verify(mapper).recordFailure(eq(KEY_B), eq("StorageException"), any(LocalDateTime.class));
    }

    @Test
    void retryPendingSwallowsQueryFailureAndReturnsZero() {
        when(mapper.selectPendingKeys(1000)).thenThrow(new RuntimeException("db unavailable"));
        assertEquals(0, service.retryPending());
        verify(storage, never()).delete(anyString());
    }
}
