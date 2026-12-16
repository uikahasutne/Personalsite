package com.personalsite.blog.media.storage;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.DirectoryNotEmptyException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.StandardOpenOption;
import java.util.regex.Pattern;

/**
 * Local filesystem implementation of {@link StorageService}.
 *
 * Security properties:
 * - keys are restricted to 32 lowercase hexadecimal characters (no user-controlled path segments);
 * - objects live under &lt;root&gt;/&lt;first-two-hex&gt;/&lt;key&gt;;
 * - symbolic links at the root, shard directory or object path are rejected;
 * - writes go to a temporary file inside the validated shard and are atomically moved without
 *   replacing an existing object, so an upload can never overwrite another object;
 * - exception messages never contain filesystem paths.
 */
@Component
public class LocalStorageService implements StorageService {

    private static final Pattern KEY_PATTERN = Pattern.compile("^[0-9a-f]{32}$");

    private final Path root;

    public LocalStorageService(@Value("${app.media.storage-dir:./data/media}") String storageDir) {
        if (storageDir == null || storageDir.isBlank()) {
            throw new IllegalStateException("Media storage directory must be configured");
        }
        Path resolved = Path.of(storageDir.trim()).toAbsolutePath().normalize();
        if (Files.exists(resolved, LinkOption.NOFOLLOW_LINKS)) {
            if (Files.isSymbolicLink(resolved)) {
                throw new IllegalStateException("Media storage root must not be a symbolic link");
            }
            if (!Files.isDirectory(resolved, LinkOption.NOFOLLOW_LINKS)) {
                throw new IllegalStateException("Media storage root is not a directory");
            }
        }
        this.root = resolved;
    }

    @Override
    public void put(String key, byte[] content) {
        if (content == null) {
            throw new StorageException("Media content is missing");
        }
        Path target = resolveTarget(key);
        Path rootReal = ensureRoot();
        Path shard = target.getParent();
        Path temp = null;
        try {
            Path shardReal = ensureShard(shard, rootReal);
            if (!target.getParent().equals(shard)) {
                throw new StorageException("Invalid media storage path");
            }
            if (Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                throw new StorageObjectExistsException("Media object already exists");
            }
            temp = Files.createTempFile(shardReal, ".upload-", ".tmp");
            Files.write(temp, content, StandardOpenOption.WRITE, StandardOpenOption.TRUNCATE_EXISTING);
            Path finalTarget = shardReal.resolve(target.getFileName().toString()).normalize();
            if (!finalTarget.getParent().equals(shardReal) || !finalTarget.startsWith(rootReal)) {
                throw new StorageException("Invalid media storage path");
            }
            try {
                Files.move(temp, finalTarget, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException ex) {
                Files.move(temp, finalTarget);
            }
            temp = null;
        } catch (FileAlreadyExistsException ex) {
            throw new StorageObjectExistsException("Media object already exists");
        } catch (StorageException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new StorageException("Unable to store media object", ex);
        } finally {
            if (temp != null) {
                try {
                    Files.deleteIfExists(temp);
                } catch (IOException ignored) {
                    // Best-effort cleanup of the temporary upload file.
                }
            }
        }
    }

    @Override
    public byte[] get(String key) {
        Path existing = existingObjectPath(key);
        if (existing == null) {
            return null;
        }
        try {
            return Files.readAllBytes(existing);
        } catch (IOException ex) {
            throw new StorageException("Unable to read media object", ex);
        }
    }

    @Override
    public boolean delete(String key) {
        Path existing = existingObjectPath(key);
        if (existing == null) {
            return false;
        }
        try {
            boolean deleted = Files.deleteIfExists(existing);
            Path shard = existing.getParent();
            if (shard != null) {
                try {
                    Files.deleteIfExists(shard);
                } catch (DirectoryNotEmptyException ignored) {
                    // Another object still lives in this shard directory.
                }
            }
            return deleted;
        } catch (IOException ex) {
            throw new StorageException("Unable to delete media object", ex);
        }
    }

    @Override
    public boolean exists(String key) {
        return existingObjectPath(key) != null;
    }

    private Path resolveTarget(String key) {
        if (key == null || !KEY_PATTERN.matcher(key).matches()) {
            throw new StorageException("Invalid media storage key");
        }
        Path target = root.resolve(key.substring(0, 2)).resolve(key).normalize();
        if (!target.startsWith(root) || target.equals(root)) {
            throw new StorageException("Invalid media storage path");
        }
        return target;
    }

    private Path ensureRoot() {
        try {
            if (Files.isSymbolicLink(root)) {
                throw new StorageException("Media storage root must not be a symbolic link");
            }
            if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) {
                Files.createDirectories(root);
            }
            if (Files.isSymbolicLink(root) || !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
                throw new StorageException("Media storage root is not a safe directory");
            }
            return root.toRealPath();
        } catch (StorageException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new StorageException("Unable to prepare media storage", ex);
        }
    }

    private Path ensureShard(Path shard, Path rootReal) throws IOException {
        if (Files.exists(shard, LinkOption.NOFOLLOW_LINKS)) {
            if (Files.isSymbolicLink(shard) || !Files.isDirectory(shard, LinkOption.NOFOLLOW_LINKS)) {
                throw new StorageException("Unsafe media storage directory");
            }
        } else {
            Files.createDirectories(shard);
        }
        if (Files.isSymbolicLink(shard) || !Files.isDirectory(shard, LinkOption.NOFOLLOW_LINKS)) {
            throw new StorageException("Unsafe media storage directory");
        }
        Path shardReal = shard.toRealPath();
        if (!shardReal.startsWith(rootReal)) {
            throw new StorageException("Unsafe media storage path");
        }
        return shardReal;
    }

    private Path existingObjectPath(String key) {
        Path target = resolveTarget(key);
        try {
            if (!Files.exists(root, LinkOption.NOFOLLOW_LINKS)) {
                return null;
            }
            if (Files.isSymbolicLink(root) || !Files.isDirectory(root, LinkOption.NOFOLLOW_LINKS)) {
                throw new StorageException("Unsafe media storage root");
            }
            Path rootReal = root.toRealPath();
            Path shard = target.getParent();
            if (!Files.exists(shard, LinkOption.NOFOLLOW_LINKS)) {
                return null;
            }
            if (Files.isSymbolicLink(shard) || !Files.isDirectory(shard, LinkOption.NOFOLLOW_LINKS)) {
                throw new StorageException("Unsafe media storage directory");
            }
            Path shardReal = shard.toRealPath();
            if (!shardReal.startsWith(rootReal)) {
                throw new StorageException("Unsafe media storage path");
            }
            if (!Files.exists(target, LinkOption.NOFOLLOW_LINKS)) {
                return null;
            }
            if (Files.isSymbolicLink(target) || !Files.isRegularFile(target, LinkOption.NOFOLLOW_LINKS)) {
                throw new StorageException("Unsafe media storage object");
            }
            Path targetReal = target.toRealPath();
            if (!targetReal.startsWith(rootReal) || !shardReal.equals(targetReal.getParent())) {
                throw new StorageException("Unsafe media storage path");
            }
            return targetReal;
        } catch (StorageException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new StorageException("Unable to inspect media object", ex);
        }
    }

}
