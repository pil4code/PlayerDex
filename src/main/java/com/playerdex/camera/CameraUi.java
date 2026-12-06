package com.playerdex.camera;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;

final class CameraUi {
    private CameraUi() {
    }

    static void text(GuiGraphicsExtractor g, Font font, CameraBounds area, String text, int color,
                     float scale, int padding, boolean leftAligned) {
        if (area == null || font.lineHeight * scale + padding * 2 > area.height()) return;
        int room = (int) Math.floor((area.width() - padding * 2) / (double) scale + 0.00001);
        if (room < 1) return;
        String label = com.playerdex.screen.TextFit.ellipsis(font, text, room);
        if (label.isEmpty()) return;
        float x = leftAligned ? area.x() + padding : area.x() + (area.width() - font.width(label) * scale) / 2;
        float y = area.y() + (area.height() - font.lineHeight * scale) / 2;
        g.pose().pushMatrix().translate(x, y).scale(scale);
        g.text(font, label, 0, 0, color, false);
        g.pose().popMatrix();
    }

    static void fill(GuiGraphicsExtractor g, CameraBounds area, int color) {
        g.fill(area.x(), area.y(), area.right(), area.bottom(), color);
    }

    static void icon(GuiGraphicsExtractor g, CameraBounds area, Icon icon, double ratio, int color) {
        icon(g, area, icon, ratio, color, 0);
    }

    static float compactIconScale(int room, int guiScale) {
        int pixels = room * guiScale;
        return pixels < 9 ? room / 9f : Math.min(5, pixels / 9) / (float) guiScale;
    }

    static void icon(GuiGraphicsExtractor g, CameraBounds area, Icon icon, double ratio, int color, int compactGuiScale) {
        int size = Math.min(area.width() - 2, area.height() - 2);
        if (size < 3) return;
        float scale = compactGuiScale > 0 ? compactIconScale(size, compactGuiScale) : Math.min(size / 9f, 1.5f);
        g.pose().pushMatrix()
                .translate(area.x() + (area.width() - 9 * scale) / 2, area.y() + (area.height() - 9 * scale) / 2)
                .scale(scale);
        switch (icon) {
            case ASPECT -> {
                int w = (int) Math.round(9 * Math.min(1, ratio));
                int h = (int) Math.round(9 * Math.min(1, 1 / ratio));
                g.outline((9 - w) / 2, (9 - h) / 2, w, h, color);
            }
            case GRID -> {
                g.fill(3, 0, 4, 9, color);
                g.fill(6, 0, 7, 9, color);
                g.fill(0, 3, 9, 4, color);
                g.fill(0, 6, 9, 7, color);
            }
            case FLASH -> {
                g.fill(4, 0, 7, 2, color);
                g.fill(3, 2, 6, 4, color);
                g.fill(2, 4, 8, 5, color);
                g.fill(5, 5, 7, 7, color);
                g.fill(4, 7, 5, 9, color);
            }
            case PLUS, MINUS -> {
                g.fill(1, 4, 8, 5, color);
                if (icon == Icon.PLUS) g.fill(4, 1, 5, 8, color);
            }
            case MENU -> {
                for (int y = 2; y <= 6; y += 2) g.fill(1, y, 8, y + 1, color);
                g.fill(2, 1, 3, 4, color);
                g.fill(6, 3, 7, 6, color);
                g.fill(4, 5, 5, 8, color);
            }
            case SHUTTER -> {
                g.fill(3, 0, 6, 1, color);
                g.fill(3, 8, 6, 9, color);
                g.fill(0, 3, 1, 6, color);
                g.fill(8, 3, 9, 6, color);
                g.fill(1, 1, 3, 3, color);
                g.fill(6, 1, 8, 3, color);
                g.fill(1, 6, 3, 8, color);
                g.fill(6, 6, 8, 8, color);
            }
            case PERSON -> {
                g.fill(3, 0, 6, 3, color);
                g.fill(2, 4, 7, 6, color);
                g.fill(1, 6, 8, 9, color);
            }
            case ZOOM -> {
                g.outline(0, 0, 6, 6, color);
                g.fill(5, 5, 7, 7, color);
                g.fill(7, 7, 9, 9, color);
            }
            case FILM -> {
                g.outline(0, 1, 9, 7, color);
                g.fill(2, 3, 7, 4, color);
                g.fill(2, 5, 7, 6, color);
            }
        }
        g.pose().popMatrix();
    }

    enum Icon { ASPECT, GRID, FLASH, PLUS, MINUS, MENU, SHUTTER, PERSON, ZOOM, FILM }
}
