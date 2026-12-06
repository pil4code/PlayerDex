package com.playerdex.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

import java.util.function.ToIntFunction;

public final class TextFit {
    private TextFit() {}

    public static String ellipsis(String text, int width, ToIntFunction<String> measure) {
        if (width <= 0 || text.isEmpty()) return "";
        if (measure.applyAsInt(text) <= width) return text;
        String mark = "…";
        if (measure.applyAsInt(mark) > width) return "";
        // Walk whole code points. The real font decides the width, including
        // translated glyphs and fallback fonts in the current client.
        for (int i = text.length(); i > 0;) {
            i = text.offsetByCodePoints(i, -1);
            String candidate = text.substring(0, i).stripTrailing() + mark;
            if (measure.applyAsInt(candidate) <= width) return candidate;
        }
        return mark;
    }

    public static String ellipsis(Font font, String text, int width) {
        return ellipsis(text, width, font::width);
    }

    static void draw(GuiGraphicsExtractor g, Font font, Component component, BookLayout.Rect bounds,
                     boolean centered, int color, int mouseX, int mouseY) {
        if (bounds.height() < 8 || bounds.width() < 1) return;
        String full = component.getString();
        String visible = ellipsis(font, full, bounds.width());
        int x = centered ? bounds.midX() - font.width(visible) / 2 : bounds.x();
        g.text(font, visible, x, bounds.y() + (bounds.height() - 8) / 2, color, false);
        if (!visible.equals(full) && bounds.contains(mouseX, mouseY)) g.setTooltipForNextFrame(component, mouseX, mouseY);
    }

    static void draw(GuiGraphicsExtractor g, Font font, String text, BookLayout.Rect bounds,
                     boolean centered, int color, int mouseX, int mouseY) {
        draw(g, font, Component.literal(text), bounds, centered, color, mouseX, mouseY);
    }
}
