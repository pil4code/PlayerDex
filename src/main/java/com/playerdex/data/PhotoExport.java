package com.playerdex.data;

import org.lwjgl.system.Platform;

import java.io.IOException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.TimeUnit;

/** Explicit local output of an existing full-resolution photo. */
public final class PhotoExport {
    public static final Path DIRECTORY = Path.of("screenshots", "playerdex");
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("uuuu-MM-dd_HH-mm-ss");
    private static final String MAC_CLIPBOARD = """
            on run argv
                set the clipboard to (read (POSIX file (item 1 of argv)) as «class PNGf»)
            end run
            """;

    private PhotoExport() {
    }

    public static Path save(Path source, Path gameDirectory, long timestamp) throws IOException {
        return save(source, gameDirectory, "PlayerDex", timestamp);
    }

    public static Path save(Path source, Path gameDirectory, String prefix, long timestamp) throws IOException {
        // Validate against the gallery's supported PNG format without decoding
        // or recompressing the image being exported.
        try (var ignored = PhotoPng.open(source)) {
            Path directory = Files.createDirectories(gameDirectory.resolve(DIRECTORY));
            Path staged = Files.createTempFile(directory, "photo-", ".tmp");
            try {
                Files.copy(source, staged, StandardCopyOption.REPLACE_EXISTING);
                String stem = prefix.replaceAll("[^A-Za-z0-9_-]+", "_").replace("-_", "-") + "-" + NAME.withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(timestamp));
                for (int copy = 1; ; copy++) {
                    String suffix = copy == 1 ? "" : "-" + copy;
                    Path destination = directory.resolve(stem + suffix + ".png");
                    try {
                        return Files.move(staged, destination);
                    } catch (FileAlreadyExistsException occupied) {
                        // Leave existing exports intact, including a simultaneous save.
                    }
                }
            } finally {
                Files.deleteIfExists(staged);
            }
        }
    }

    public static void copy(Path source, long nativeWindow) throws IOException {
        // Minecraft starts AWT in headless mode. Use each platform's local
        // image clipboard without changing that global JVM setting.
        if (Platform.get() == Platform.WINDOWS) {
            WindowsPhotoClipboard.copy(PhotoPng.readFull(source), nativeWindow);
            return;
        }
        try (var ignored = PhotoPng.open(source)) {
            switch (Platform.get()) {
                case MACOSX -> copyWithCommand(List.of("/usr/bin/osascript", "-e", MAC_CLIPBOARD,
                        source.toAbsolutePath().toString()), null);
                case LINUX -> {
                    List<String> command = System.getenv("WAYLAND_DISPLAY") != null
                            ? List.of("wl-copy", "--type", "image/png")
                            : List.of("xclip", "-selection", "clipboard", "-t", "image/png", "-i");
                    copyWithCommand(command, source);
                }
                default -> throw new IOException("Image clipboard is unavailable on this platform");
            }
        }
    }

    private static void copyWithCommand(List<String> command, Path input) throws IOException {
        var builder = new ProcessBuilder(command)
                .redirectOutput(ProcessBuilder.Redirect.DISCARD)
                .redirectError(ProcessBuilder.Redirect.DISCARD);
        if (input != null) {
            builder.redirectInput(input.toFile());
        }
        Process process = builder.start();
        try {
            if (!process.waitFor(5, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new IOException("The image clipboard did not respond");
            }
            if (process.exitValue() != 0) {
                throw new IOException("The image clipboard rejected the PNG");
            }
        } catch (InterruptedException interrupted) {
            process.destroyForcibly();
            Thread.currentThread().interrupt();
            throw new IOException("Copying the image was interrupted", interrupted);
        }
    }
}
