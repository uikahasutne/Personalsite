package com.personalsite.blog.media.storage;

/**
 * Raised when a storage key already exists. Callers must generate a new key instead of
 * overwriting the existing object.
 */
public class StorageObjectExistsException extends StorageException {

    public StorageObjectExistsException(String message) {
        super(message);
    }
}
