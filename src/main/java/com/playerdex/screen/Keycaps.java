package com.playerdex.screen;

import net.minecraft.ChatFormatting;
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
        // GLFW can return a single punctuation glyph even when Minecraft has a name for the key.
        if (text.length() == 1 && !Character.isLetterOrDigit(text.charAt(0)) && translation.startsWith("key.keyboard."))
            return Component.translatableWithFallback(translation, translation.substring("key.keyboard.".length()).replace('.', ' '));
        return display;
    }

    public static Component hint(KeyMapping key) {
        return Component.translatable("playerdex.key.cap", name(key)).withStyle(ChatFormatting.GOLD);
    }

    static void draw(GuiGraphicsExtractor g, Font font, KeyMapping key, BookLayout.Rect area, int x, int y) {
        var name = name(key);
        int width = Math.min(area.width(), font.width(name) + 6);
        if (width < 7 || area.height() < 11) return;
        g.fill(area.x(), area.y(), area.x() + width, area.y() + 11, 0xFF947254);
        g.fill(area.x() + 1, area.y() + 1, area.x() + width - 1, area.y() + 9, 0xFFFFEAC3);
        TextFit.draw(g, font, name, new BookLayout.Rect(area.x() + 3, area.y() + 1, width - 6, 8),
                true, BookTheme.INK, x, y);
    }
}
