package com.playerdex.data;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.UUID;

final class LocalJson {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private LocalJson() {
    }

    static <T> T read(Path path, Class<T> type) throws IOException {
        try (var reader = Files.newBufferedReader(path)) {
            return GSON.fromJson(reader, type);
        }
    }

    static <T> T read(byte[] json, Class<T> type) throws IOException {
        try { return GSON.fromJson(new String(json, java.nio.charset.StandardCharsets.UTF_8), type); }
        catch (RuntimeException invalid) { throw new IOException("Invalid PlayerDex data", invalid); }
    }

    static byte[] bytes(Object value) { return GSON.toJson(value).getBytes(java.nio.charset.StandardCharsets.UTF_8); }

    static <T> T convert(com.google.gson.JsonElement json, Class<T> type) {
        return GSON.fromJson(json, type);
    }

    static void write(Path path, Object value) throws IOException {
        replace(path, temporary -> {
            try (var writer = Files.newBufferedWriter(temporary)) {
                GSON.toJson(value, writer);
            }
        });
    }

    static void replace(Path path, TempWriter write) throws IOException {
        Files.createDirectories(path.getParent());
        Path temporary = Files.createTempFile(path.getParent(), "playerdex-", ".tmp");
        try {
            write.write(temporary);
            try {
                Files.move(temporary, path, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(temporary, path, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    @FunctionalInterface
    interface TempWriter {
        void write(Path path) throws IOException;
    }

    private static Path brokenName(Path path) throws IOException {
        if (Files.isDirectory(path)) {
            throw new IOException("Expected a PlayerDex file at " + path);
        }
        String name = path.getFileName().toString();
        return path.resolveSibling(name.substring(0, name.length() - 5) + ".broken-" + UUID.randomUUID() + ".json");
    }

    /** Keeps the damaged original beside the repaired file. */
    static Path copyBackup(Path path) throws IOException {
        try { return Files.copy(path, brokenName(path)); }
        catch (NoSuchFileException ignored) { return null; }
    }

    static Path backup(Path path) throws IOException {
        Path backup = brokenName(path);
        try {
            return Files.move(path, backup);
        } catch (NoSuchFileException ignored) {
            return null;
        }
    }
}
