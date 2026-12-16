package com.personalsite.blog.media.storage;

/**
 * Storage abstraction for normalized media objects. The initial implementation stores files
 * under a validated local directory; a future MinIO/OSS implementation can replace it without
 * changing the media API or database metadata.
 *
 * Implementations never expose disk paths to callers and must reject keys that could escape
 * their storage root.
 */
public interface StorageService {

    /**
     * Stores the given bytes under the supplied collision-resistant key.
     *
     * @throws StorageObjectExistsException if an object with this key already exists (never overwrites)
     * @throws StorageException             for any other storage failure
     */
    void put(String key, byte[] content);

    /**
     * Returns the stored bytes, or {@code null} when the object does not exist.
     *
     * @throws StorageException for unsafe paths, symbolic links or I/O failures
     */
    byte[] get(String key);

    /**
     * Deletes the object if present. Returns {@code true} when an object was removed.
     *
     * @throws StorageException for unsafe paths, symbolic links or I/O failures
     */
    boolean delete(String key);

    boolean exists(String key);
}
