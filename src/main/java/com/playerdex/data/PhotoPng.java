package com.playerdex.data;

import javax.imageio.ImageIO;
import javax.imageio.stream.ImageInputStream;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Reads stored photo PNGs within the same bounds used by the gallery. */
public final class PhotoPng {
    private static final long MAX_BYTES = 32L * 1024 * 1024;
    private static final int MAX_AXIS = 3000;
    private static final long SIGNATURE = 0x89504E470D0A1A0AL;
    private static final int IHDR = 0x49484452;

    private PhotoPng() {
    }

    public static BufferedImage read(Path path, int maximumEdge) throws IOException {
        try (var input = open(path)) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) {
                throw new IOException("No PlayerDex PNG reader is available");
            }
            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                return downscale(reader.read(0), maximumEdge);
            } finally {
                reader.dispose();
            }
        }
    }

    public static BufferedImage downscale(BufferedImage source, int maximumEdge) {
        int edge = Math.max(source.getWidth(), source.getHeight());
        if (edge <= maximumEdge) return source;
        int width = Math.max(1, (int) Math.round(source.getWidth() * maximumEdge / (double) edge));
        int height = Math.max(1, (int) Math.round(source.getHeight() * maximumEdge / (double) edge));
        // Halve in stages so distant pixels contribute before the final bilinear pass.
        var scaled = source;
        while (scaled.getWidth() != width || scaled.getHeight() != height) {
            int nextWidth = Math.max(width, scaled.getWidth() / 2);
            int nextHeight = Math.max(height, scaled.getHeight() / 2);
            var next = new BufferedImage(nextWidth, nextHeight, BufferedImage.TYPE_INT_ARGB);
            var graphics = next.createGraphics();
            try {
                graphics.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION, java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                graphics.drawImage(scaled, 0, 0, nextWidth, nextHeight, null);
            } finally { graphics.dispose(); }
            if (scaled != source) scaled.flush();
            scaled = next;
        }
        return scaled;
    }

    public static BufferedImage readFull(Path path) throws IOException {
        return read(path, MAX_AXIS);
    }

    static ImageInputStream open(Path path) throws IOException {
        if (Files.size(path) > MAX_BYTES) {
            throw new IOException("Photo file is too large");
        }
        var input = ImageIO.createImageInputStream(path.toFile());
        if (input == null) {
            throw new IOException("Could not open PlayerDex photo");
        }
        try {
            if (input.readLong() != SIGNATURE || input.readInt() != 13 || input.readInt() != IHDR) {
                throw new IOException("Invalid PlayerDex PNG header");
            }
            int width = input.readInt();
            int height = input.readInt();
            if (width < 1 || height < 1 || width > MAX_AXIS || height > MAX_AXIS) {
                throw new IOException("Unsupported PlayerDex photo dimensions");
            }
            input.seek(0);
            return input;
        } catch (IOException | RuntimeException failure) {
            try {
                input.close();
            } catch (IOException closeFailure) {
                failure.addSuppressed(closeFailure);
            }
            throw failure;
        }
    }
}
