package com.playerdex.camera;

import com.mojang.blaze3d.platform.NativeImage;
import com.playerdex.data.PhotoStore;
import com.playerdex.data.PhotoQuality;

import java.awt.Color;
import java.awt.Font;
import java.awt.Rectangle;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;

final class PhotoFrame {
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.SHORT);

    private PhotoFrame() {
    }

    static Composed compose(NativeImage screenshot, ViewfinderFrame frame, String username, long takenAt,
                            PhotoQuality quality, com.playerdex.data.PhotoLook look) throws IOException {
        var crop = frame.framebufferRect();
        var size = quality.sceneSize(crop.width, crop.height);
        var layout = layout(size.width, size.height);
        int margin = layout.scene().x();
        var photo = new BufferedImage(layout.width(), layout.height(), BufferedImage.TYPE_INT_RGB);
        var graphics = photo.createGraphics();
        try {
            graphics.setColor(new Color(0xFFF9EE));
            graphics.fillRect(0, 0, layout.width(), layout.height());
            graphics.setColor(new Color(0x28231E));
            graphics.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            graphics.setFont(new Font(Font.SANS_SERIF, Font.BOLD, Math.max(7, (int)(margin * 1.1))));
            graphics.drawString(username, margin, size.height + margin * 3);
            graphics.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, Math.max(6, margin)));
            graphics.drawString(DATE.withLocale(com.playerdex.UiText.locale()).withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(takenAt)),
                    margin, size.height + margin * 4 + Math.max(4, margin / 5));
        } finally { graphics.dispose(); }

        var picture = layout.scene();
        var scene = new Rectangle(picture.x(), picture.y(), picture.width(), picture.height());
        int[] row = new int[scene.width];
        // An area box filter reads the original crop directly. Even over the
        // Native cap, we avoid a second framebuffer-sized allocation.
        boolean hasColor = false;
        for (int y = 0; y < scene.height; y++) {
            int fromY = crop.y + y * crop.height / scene.height;
            int toY = crop.y + (y + 1) * crop.height / scene.height;
            for (int x = 0; x < row.length; x++) {
                int fromX = crop.x + x * crop.width / row.length;
                int toX = crop.x + (x + 1) * crop.width / row.length;
                long red = 0, green = 0, blue = 0;
                for (int sy = fromY; sy < toY; sy++) {
                    for (int sx = fromX; sx < toX; sx++) {
                        int pixel = screenshot.getPixel(sx, sy);
                        hasColor |= (pixel & 0xFFFFFF) != 0;
                        red += (pixel >>> 16) & 255;
                        green += (pixel >>> 8) & 255;
                        blue += pixel & 255;
                    }
                }
                int count = (toX - fromX) * (toY - fromY);
                row[x] = 0xFF000000 | ((int) (red / count) << 16) | ((int) (green / count) << 8) | (int) (blue / count);
            }
            look.develop(row);
            photo.setRGB(scene.x, scene.y + y, row.length, 1, row, 0, row.length);
        }
        if (!hasColor) {
            throw new IOException("Photo framebuffer crop contains no color data");
        }
        return new Composed(photo, scene);
    }

    static com.playerdex.data.PhotoPaper.Layout layout(int width, int height) {
        return com.playerdex.data.PhotoPaper.fit(width, height);
    }

    record Composed(BufferedImage image, Rectangle scene) {
        com.playerdex.data.PhotoPaper.Region region() {
            return new com.playerdex.data.PhotoPaper.Region(scene.x, scene.y, scene.width, scene.height);
        }
    }
}
