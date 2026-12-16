package com.personalsite.blog.media.storage;

/**
 * Generic storage failure. Messages are intentionally free of filesystem paths so they can
 * never leak into API responses or logs.
 */
public class StorageException extends RuntimeException {

    public StorageException(String message) {
        super(message);
    }

    public StorageException(String message, Throwable cause) {
        super(message, cause);
    }
}
