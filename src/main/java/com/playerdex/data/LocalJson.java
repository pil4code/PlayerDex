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

    static Path backup(Path path) throws IOException {
        if (Files.isDirectory(path)) {
            throw new IOException("Expected a PlayerDex file at " + path);
        }
        String name = path.getFileName().toString();
        Path backup = path.resolveSibling(name.substring(0, name.length() - 5) + ".broken-" + UUID.randomUUID() + ".json");
        try {
            return Files.move(path, backup);
        } catch (NoSuchFileException ignored) {
            return null;
        }
    }
}
