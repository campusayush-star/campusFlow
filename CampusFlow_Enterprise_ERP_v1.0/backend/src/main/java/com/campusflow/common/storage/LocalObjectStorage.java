package com.campusflow.common.storage;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Filesystem storage for local development and tests. */
public class LocalObjectStorage implements ObjectStorage {
    private final Path root;

    public LocalObjectStorage(Path root) {
        this.root = root.toAbsolutePath().normalize();
        try { Files.createDirectories(this.root); } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    private Path resolve(String key) {
        Path p = root.resolve(key).normalize();
        if (!p.startsWith(root)) throw new IllegalArgumentException("Invalid object key");
        return p;
    }

    @Override public void put(String key, byte[] content, String contentType) {
        try {
            Path p = resolve(key);
            Files.createDirectories(p.getParent());
            Files.write(p, content);
        } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    @Override public InputStream get(String key) {
        try { return Files.newInputStream(resolve(key)); } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    @Override public void delete(String key) {
        try { Files.deleteIfExists(resolve(key)); } catch (IOException e) { throw new UncheckedIOException(e); }
    }

    @Override public String backendName() { return "local"; }
}
