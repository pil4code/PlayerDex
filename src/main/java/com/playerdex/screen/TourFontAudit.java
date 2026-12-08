package com.playerdex.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Style;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.SortedSet;
import java.util.TreeSet;

/** The game exposes no public glyph availability query. This runs only during a maintainer tour. */
final class TourFontAudit {
    private final Font font;
    private final HashMap<Integer, Boolean> coverage = new HashMap<>();
    private final SortedSet<Integer> missing = new TreeSet<>();
    private Method lookup;
    private Object missingGlyph;

    TourFontAudit(Font font) {
        this.font = font;
        try {
            lookup = Font.class.getDeclaredMethod("getGlyph", int.class, Style.class);
            lookup.setAccessible(true);
            // This Unicode noncharacter has no visual representation in the game's font.
            missingGlyph = lookup.invoke(font, 0x10FFFF, Style.EMPTY);
        } catch (ReflectiveOperationException | RuntimeException failure) {
            lookup = null;
        }
    }

    void check(Font activeFont, String text) {
        if (lookup == null || font != activeFont) return;
        text.codePoints().filter(code -> !Character.isWhitespace(code)).forEach(code -> {
            if (!coverage.computeIfAbsent(code, this::supports)) missing.add(code);
        });
    }

    private boolean supports(int code) {
        if (lookup == null) return true;
        try {
            return lookup.invoke(font, code, Style.EMPTY) != missingGlyph;
        } catch (ReflectiveOperationException | RuntimeException failure) {
            lookup = null;
            return true;
        }
    }

    String report() {
        if (lookup == null) return "Missing glyph check unavailable with this font API.";
        if (missing.isEmpty()) return "Missing glyph check: none in PlayerDex fitted text.";
        return "Missing glyph check: " + String.join(", ", missing.stream().map(code -> "U+%04X".formatted(code)).toList());
    }
}
