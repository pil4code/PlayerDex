package com.playerdex.screen;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

public final class Keycaps {
    private Keycaps() {}

    public static Component name(KeyMapping key) {
        if (key.isUnbound()) return Component.translatable("playerdex.key.unbound");
        String translation = key.saveString();
        var display = key.getTranslatedKeyMessage();
        String text = display.getString();
        // The window library can return a single punctuation glyph even when Minecraft has a name for the key.
        if (text.length() == 1 && !Character.isLetterOrDigit(text.charAt(0)) && translation.startsWith("key.keyboard."))
            return Component.translatableWithFallback(translation, translation.substring("key.keyboard.".length()).replace('.', ' '));
        return display;
    }

    public static int width(Font font, Component name) { return font.width(name) + 6; }

    static void draw(GuiGraphicsExtractor g, Font font, KeyMapping key, BookLayout.Rect area, int x, int y) {
        draw(g, font, name(key), area.x(), area.y(), area.width(), area.height(), x, y);
    }

    public static void draw(GuiGraphicsExtractor g, Font font, Component name, int left, int top, int available) {
        draw(g, font, name, left, top, available, 11, -1, -1);
    }

    private static void draw(GuiGraphicsExtractor g, Font font, Component name,
                             int left, int top, int available, int height, int x, int y) {
        int width = Math.min(available, width(font, name));
        if (width < 7 || height < 11) return;
        g.fill(left, top, left + width, top + 11, 0xFF947254);
        g.fill(left + 1, top + 1, left + width - 1, top + 9, 0xFFFFEAC3);
        TextFit.draw(g, font, name, new BookLayout.Rect(left + 3, top + 1, width - 6, 8),
                true, BookTheme.INK, x, y);
    }
}
