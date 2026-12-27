package com.playerdex.data;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;

/** Draws one player as a picture to share. Notes and old names are private, so there is no way to pass them in. */
public final class ShareCard {
    public static final int WIDTH = 1200, HEIGHT = 675;
    private static final int INK = 0x472D22, MUTED = 0x755638;
    private final BufferedImage glyphs;

    /** @param glyphs the game's 16 by 16 sheet of ASCII letters, or null to use a system font */
    public ShareCard(BufferedImage glyphs) {
        this.glyphs = glyphs == null || glyphs.getWidth() < 128 || glyphs.getWidth() != glyphs.getHeight()
                || glyphs.getWidth() % 16 != 0 ? null : glyphs;
    }

    public record Chip(String label, int color) {}
    public record Stat(String label, String value) {}
    public record Content(String name, String motto, String tier, int tierColor, List<Chip> tags, List<Stat> stats,
                          int frame, int backdrop) {}

    public BufferedImage draw(Content card, int[] skin, boolean slim, BufferedImage photo) {
        var image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            cover(g);
            portrait(g, card, skin, slim);
            int right = photo == null ? 1110 : 785;
            text(g, card, 420, right);
            if (photo != null) polaroid(g, photo);
            write(g, "PlayerDex", 1110 - width(g, "PlayerDex", 3), 590, 3, 0xB08C62);
        } finally { g.dispose(); }
        return image;
    }

    private static void cover(Graphics2D g) {
        g.setColor(new Color(0x5A3527));
        g.fillRect(0, 0, WIDTH, HEIGHT);
        // The same small grain every time, so two cards of one player match.
        var grain = new java.util.Random(27);
        for (int i = 0; i < 5200; i++) {
            g.setColor(new Color(i % 2 == 0 ? 0x643D2D : 0x502E22));
            g.fillRect(grain.nextInt(WIDTH / 3) * 3, grain.nextInt(HEIGHT / 3) * 3, 3, 3);
        }
        g.setColor(new Color(0xC79A62));
        for (int x = 15; x < WIDTH - 15; x += 18) { g.fillRect(x, 12, 9, 3); g.fillRect(x, HEIGHT - 15, 9, 3); }
        for (int y = 15; y < HEIGHT - 15; y += 18) { g.fillRect(12, y, 3, 9); g.fillRect(WIDTH - 15, y, 3, 9); }
        g.setColor(new Color(0x3B2119));
        g.fillRect(33, 36, WIDTH - 66, HEIGHT - 66);
        g.setColor(new Color(0xF6E9CF));
        g.fillRect(36, 33, WIDTH - 72, HEIGHT - 69);
        for (int i = 0; i < 1500; i++) {
            g.setColor(new Color(i % 2 == 0 ? 0xF9EFDA : 0xF0E0C2));
            g.fillRect(36 + grain.nextInt((WIDTH - 72) / 3) * 3, 33 + grain.nextInt((HEIGHT - 69) / 3) * 3, 3, 3);
        }
    }

    private static void portrait(Graphics2D g, Content card, int[] skin, boolean slim) {
        g.setColor(new Color(0, 0, 0, 45));
        g.fillRect(78, 78, 300, 528);
        g.setColor(new Color(card.frame()));
        g.fillRect(72, 72, 300, 528);
        g.setColor(new Color(card.backdrop()));
        g.fillRect(84, 84, 276, 504);
        if (skin == null || skin.length != 64 * 64) return;
        int unit = 14, x = 222 - 8 * unit, y = 336 - 16 * unit;
        int arm = slim ? 3 : 4;
        g.setColor(new Color(0, 0, 0, 40));
        g.fillOval(222 - 110, y + 32 * unit - 12, 220, 24);
        // Front faces only: base layer first, then hat, jacket, sleeves and trousers.
        for (int layer = 0; layer < 2; layer++) {
            boolean outer = layer == 1;
            part(g, skin, 4, outer ? 36 : 20, 4, 12, x + 4 * unit, y + 20 * unit, unit, outer);
            part(g, skin, outer ? 4 : 20, 52, 4, 12, x + 8 * unit, y + 20 * unit, unit, outer);
            part(g, skin, 20, outer ? 36 : 20, 8, 12, x + 4 * unit, y + 8 * unit, unit, outer);
            part(g, skin, 44, outer ? 36 : 20, arm, 12, x + (4 - arm) * unit, y + 8 * unit, unit, outer);
            part(g, skin, outer ? 52 : 36, 52, arm, 12, x + 12 * unit, y + 8 * unit, unit, outer);
            part(g, skin, outer ? 40 : 8, 8, 8, 8, x + 4 * unit, y, unit, outer);
        }
    }

    /** Skins ignore transparency in the base layer, like the game does. */
    private static void part(Graphics2D g, int[] skin, int u, int v, int w, int h, int x, int y, int unit, boolean outer) {
        for (int row = 0; row < h; row++) for (int column = 0; column < w; column++) {
            int pixel = skin[(v + row) * 64 + u + column];
            if (outer && pixel >>> 24 == 0) continue;
            g.setColor(new Color(pixel, outer));
            g.fillRect(x + column * unit, y + row * unit, unit, unit);
        }
    }

    private void text(Graphics2D g, Content card, int left, int right) {
        int room = right - left;
        int scale = 8;
        while (scale > 3 && width(g, card.name(), scale) > room) scale--;
        write(g, fit(g, card.name(), scale, room), left, 84 + (64 - scale * 8) / 2, scale, INK);
        int y = 168;
        if (card.motto() != null && !card.motto().isBlank()) {
            write(g, fit(g, card.motto(), 3, room), left, y, 3, MUTED);
            y += 42;
        }
        g.setColor(new Color(card.tierColor()));
        g.fillPolygon(new int[]{left + 14, left + 28, left + 14, left}, new int[]{y, y + 14, y + 28, y + 14}, 4);
        g.setColor(new Color(255, 255, 255, 90));
        g.fillPolygon(new int[]{left + 14, left + 14, left}, new int[]{y, y + 14, y + 14}, 3);
        write(g, fit(g, card.tier(), 4, room - 42), left + 42, y - 1, 4, card.tierColor());
        y += 50;
        int x = left;
        int rows = 1;
        for (var chip : card.tags()) {
            String label = fit(g, chip.label(), 2, room - 20);
            int w = width(g, label, 2) + 20;
            if (x + w > right) {
                if (rows++ == 2) break;
                x = left;
                y += 36;
            }
            g.setColor(new Color(chip.color()));
            g.fillRoundRect(x, y, w, 28, 8, 8);
            write(g, label, x + 10, y + 6, 2, INK);
            x += w + 8;
        }
        if (!card.tags().isEmpty()) y += 46;
        g.setColor(new Color(0xD9C19A));
        g.fillRect(left, y, room, 3);
        y += 24;
        for (var stat : card.stats()) {
            if (y > 560) break;
            // Long dates and translations get smaller letters before anything is cut.
            int size = width(g, stat.label(), 3) + 18 + width(g, stat.value(), 3) <= room ? 3 : 2;
            String value = fit(g, stat.value(), size, room * 2 / 3);
            int valueWidth = width(g, value, size);
            write(g, fit(g, stat.label(), size, room - valueWidth - 18), left, y, size, MUTED);
            write(g, value, right - valueWidth, y, size, INK);
            y += 45;
        }
    }

    private static void polaroid(Graphics2D g, BufferedImage photo) {
        double scale = Math.min(285.0 / photo.getWidth(), 420.0 / photo.getHeight());
        int w = (int) Math.round(photo.getWidth() * scale), h = (int) Math.round(photo.getHeight() * scale);
        var picture = PhotoPng.downscale(photo, Math.max(w, h) * 2);
        var old = g.getTransform();
        g.rotate(Math.toRadians(3), 966, 310);
        int x = 966 - w / 2, y = 310 - h / 2;
        g.setColor(new Color(0, 0, 0, 55));
        g.fillRect(x + 7, y + 9, w, h);
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BICUBIC);
        g.drawImage(picture, x, y, w, h, null);
        g.setColor(new Color(0xD8, 0xBE, 0x86, 205));
        g.fillRect(966 - 45, y - 15, 90, 30);
        g.setTransform(old);
    }

    private boolean pixel(String text) {
        return glyphs != null && text.chars().allMatch(c -> c >= 32 && c < 127);
    }

    private static Font system(int scale) { return new Font(Font.SANS_SERIF, Font.BOLD, scale * 8); }

    private int width(Graphics2D g, String text, int scale) {
        if (!pixel(text)) return g.getFontMetrics(system(scale)).stringWidth(text);
        int total = 0;
        for (int i = 0; i < text.length(); i++) total += advance(text.charAt(i));
        return Math.max(0, total - 1) * scale;
    }

    /** Glyph width in eighths of a cell, with one empty column after it. */
    private int advance(char c) {
        if (c == ' ') return 4;
        int cell = glyphs.getWidth() / 16;
        for (int column = cell - 1; column >= 0; column--) for (int row = 0; row < cell; row++) {
            if (glyphs.getRGB(c % 16 * cell + column, c / 16 * cell + row) >>> 24 != 0) return (column * 8 / cell) + 2;
        }
        return 4;
    }

    private String fit(Graphics2D g, String text, int scale, int room) {
        if (width(g, text, scale) <= room) return text;
        String cut = text;
        while (!cut.isEmpty()) {
            cut = cut.substring(0, cut.offsetByCodePoints(cut.length(), -1)).stripTrailing();
            if (width(g, cut + "...", scale) <= room) return cut + "...";
        }
        return "";
    }

    private void write(Graphics2D g, String text, int x, int y, int scale, int color) {
        g.setColor(new Color(color & 0xFFFFFF));
        if (!pixel(text)) {
            g.setFont(system(scale));
            g.drawString(text, x, y + scale * 7);
            return;
        }
        int cell = glyphs.getWidth() / 16;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            for (int row = 0; row < cell; row++) for (int column = 0; column < cell; column++) {
                if (glyphs.getRGB(c % 16 * cell + column, c / 16 * cell + row) >>> 24 < 128) continue;
                int left = x + column * 8 * scale / cell, top = y + row * 8 * scale / cell;
                g.fillRect(left, top, x + (column + 1) * 8 * scale / cell - left, y + (row + 1) * 8 * scale / cell - top);
            }
            x += advance(c) * scale;
        }
    }
}
