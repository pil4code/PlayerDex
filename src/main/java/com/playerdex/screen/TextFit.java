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

    static java.util.List<String> captionLines(String text, int width, boolean twoLines, ToIntFunction<String> measure) {
        if (!twoLines || measure.applyAsInt(text) <= width) return java.util.List.of(ellipsis(text, width, measure));
        int end = 0;
        while (end < text.length()) {
            int next = text.offsetByCodePoints(end, 1);
            if (measure.applyAsInt(text.substring(0, next)) > width) break;
            end = next;
        }
        if (end == 0) return java.util.List.of(ellipsis(text, width, measure));
        int space = text.lastIndexOf(' ', end - 1);
        if (space > end / 2) end = space;
        return java.util.List.of(text.substring(0, end).stripTrailing(), ellipsis(text.substring(end).stripLeading(), width, measure));
    }

    public static String ellipsis(Font font, String text, int width) {
        String visible = ellipsis(text, width, font::width);
        var tour = com.playerdex.PlayerDexClient.tour();
        if (tour != null) tour.auditText(font, visible);
        return visible;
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

    /** Messages on an otherwise empty page can use as many lines as they need. */
    static void wrapped(GuiGraphicsExtractor g, Font font, Component text, BookLayout.Rect area, int color) {
        int y = area.y();
        for (var line : font.split(text, Math.max(1, area.width()))) {
            if (y + 9 > area.bottom()) break;
            g.text(font, line, area.x(), y, color, false);
            y += 11;
        }
    }

    static void draw(GuiGraphicsExtractor g, Font font, String text, BookLayout.Rect bounds,
                     boolean centered, int color, int mouseX, int mouseY) {
        draw(g, font, Component.literal(text), bounds, centered, color, mouseX, mouseY);
    }
}
