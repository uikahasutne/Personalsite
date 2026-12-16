package com.personalsite.blog.media.storage;

import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LocalStorageServiceTest {

    private static final String KEY_A = "0123456789abcdef0123456789abcdef";
    private static final String KEY_B = "fedcba9876543210fedcba9876543210";

    @TempDir
    Path tempDir;

    @Test
    void storesReadsDeletesAndNeverLeavesTempFiles() throws IOException {
        LocalStorageService storage = new LocalStorageService(tempDir.toString());
        byte[] content = "normalized-bytes".getBytes(StandardCharsets.UTF_8);

        storage.put(KEY_A, content);
        assertTrue(storage.exists(KEY_A));
        assertArrayEquals(content, storage.get(KEY_A));
        try (var files = Files.walk(tempDir)) {
            assertTrue(files.noneMatch(path -> path.getFileName().toString().startsWith(".upload-")),
                    "temporary upload file cleaned up");
        }

        assertTrue(storage.delete(KEY_A));
        assertFalse(storage.exists(KEY_A));
        assertNull(storage.get(KEY_A));
        assertFalse(storage.delete(KEY_A));
    }

    @Test
    void neverOverwritesExistingObject() {
        LocalStorageService storage = new LocalStorageService(tempDir.toString());
        byte[] first = "first".getBytes(StandardCharsets.UTF_8);
        byte[] second = "second".getBytes(StandardCharsets.UTF_8);

        storage.put(KEY_A, first);
        assertThrows(StorageObjectExistsException.class, () -> storage.put(KEY_A, second));
        assertArrayEquals(first, storage.get(KEY_A), "existing object must remain unchanged");
    }

    @Test
    void rejectsInvalidKeysWithoutTouchingFilesystem() {
        LocalStorageService storage = new LocalStorageService(tempDir.toString());
        byte[] content = "x".getBytes(StandardCharsets.UTF_8);
        for (String key : new String[]{null, "", "abc", "0123456789ABCDEF0123456789ABCDEF",
                "0123456789abcdef0123456789abcde", "0123456789abcdef0123456789abcdef0",
                "../0123456789abcdef0123456789ab", "0123456789abcdef/123456789abcdef"}) {
            assertThrows(StorageException.class, () -> storage.put(key, content), "put key=" + key);
            assertThrows(StorageException.class, () -> storage.get(key), "get key=" + key);
            assertThrows(StorageException.class, () -> storage.exists(key), "exists key=" + key);
            assertThrows(StorageException.class, () -> storage.delete(key), "delete key=" + key);
        }
        assertEquals(0, tempDir.toFile().list().length, "invalid keys never create files or dirs");
    }

    @Test
    void rejectsRootSymlink() throws IOException {
        Path realRoot = Files.createDirectory(tempDir.resolve("real-root"));
        Path link = tempDir.resolve("root-link");
        createSymlinkOrSkip(link, realRoot);

        assertThrows(IllegalStateException.class, () -> new LocalStorageService(link.toString()));
        assertTrue(Files.isDirectory(realRoot), "target directory untouched");
    }

    @Test
    void rejectsObjectSymlinkWithoutReadingOrDeletingTarget() throws IOException {
        LocalStorageService storage = new LocalStorageService(tempDir.toString());
        Path outside = tempDir.resolve("outside-secret.txt");
        byte[] secret = "outside-secret".getBytes(StandardCharsets.UTF_8);
        Files.write(outside, secret);
        Path shard = Files.createDirectories(tempDir.resolve(KEY_B.substring(0, 2)));
        Path objectLink = shard.resolve(KEY_B);
        createSymlinkOrSkip(objectLink, outside);

        assertThrows(StorageException.class, () -> storage.get(KEY_B));
        assertThrows(StorageException.class, () -> storage.delete(KEY_B));
        assertArrayEquals(secret, Files.readAllBytes(outside), "symlink target must remain intact");
    }

    private static void createSymlinkOrSkip(Path link, Path target) throws IOException {
        try {
            Files.createSymbolicLink(link, target);
        } catch (UnsupportedOperationException | IOException | SecurityException ex) {
            Assumptions.assumeTrue(false, "Symbolic links are not supported in this environment: "
                    + ex.getClass().getSimpleName());
        }
    }
}
