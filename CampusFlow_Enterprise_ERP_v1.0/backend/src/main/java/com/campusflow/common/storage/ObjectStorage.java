package com.campusflow.common.storage;

import java.io.InputStream;

/** S3-compatible object storage abstraction. Keys are always tenant-prefixed. */
public interface ObjectStorage {
    void put(String key, byte[] content, String contentType);
    InputStream get(String key);
    void delete(String key);
    String backendName();
}
