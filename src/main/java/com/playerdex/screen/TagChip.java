package com.playerdex.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

final class TagChip {
    private TagChip() {}
    static int color(String name) {
        return switch (name) {
            case "teal" -> 0xFFB7D5C7;
            case "plum" -> 0xFFD6BFDD;
            case "rose" -> 0xFFE8BCB4;
            case "moss" -> 0xFFCBD2A5;
            case "ink" -> 0xFFB5C4D5;
            default -> 0xFFEAD8B2;
        };
    }

    static UiIcon icon(String icon) {
        return switch (icon) {
            case "star" -> UiIcon.STAR;
            case "book" -> UiIcon.BOOK;
            case "camera" -> UiIcon.CAMERA;
            case "flag" -> UiIcon.FLAG;
            default -> null;
        };
    }

    static int width(Font font, Component label, UiIcon icon) {
        return font.width(label) + (icon == null ? 6 : 17);
    }

    static void draw(GuiGraphicsExtractor g, Font font, BookLayout.Rect bounds, Component label, UiIcon icon,
                     int background, int ink, int mouseX, int mouseY) {
        g.fill(bounds.x(), bounds.y(), bounds.right(), bounds.bottom(), background);
        if (icon != null) {
            if (bounds.width() < 18) {
                icon.centered(g, bounds, ink);
                if (!label.getString().isEmpty() && bounds.contains(mouseX, mouseY)) g.setTooltipForNextFrame(label, mouseX, mouseY);
                return;
            }
            icon.draw(g, bounds.x() + 2, bounds.y() + (bounds.height() - 9) / 2, 9, ink);
        }
        int inset = icon == null ? 3 : 14;
        TextFit.draw(g, font, label, new BookLayout.Rect(bounds.x() + inset, bounds.y(),
                bounds.width() - inset - 3, bounds.height()), false, ink, mouseX, mouseY);
    }
}
