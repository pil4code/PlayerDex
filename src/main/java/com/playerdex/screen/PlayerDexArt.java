package com.playerdex.screen;

import net.minecraft.resources.Identifier;
import net.minecraft.client.gui.GuiGraphicsExtractor;

public final class PlayerDexArt {
    public static final Identifier CAMERA = texture("camera");
    public static final Identifier POLAROID = texture("polaroid");
    public static final Identifier CAMERA_BACK = texture("camera_back");
    public static final Identifier CAMERA_GLARE = texture("camera_glare");
    public static final Identifier CAMERA_CORNER = texture("camera_corner");
    public static final Identifier CAMERA_LCD = texture("camera_lcd");
    public static final Identifier CAMERA_CONTROL = texture("camera_control");

    private PlayerDexArt() {
    }

    static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath("playerdex", "textures/gui/playerdex/" + name + ".png");
    }

    public static void panel(GuiGraphicsExtractor graphics, Identifier texture, int x, int y, int w, int h) {
        if (w < 1 || h < 1) {
            return;
        }
        // All panel textures are 24 by 24 with a six-pixel border.
        int bx = Math.min(6, w / 2);
        int by = Math.min(6, h / 2);
        for (int row = 0; row < 3; row++) {
            int top = y + (row == 0 ? 0 : row == 1 ? by : h - by);
            int bottom = y + (row == 0 ? by : row == 1 ? h - by : h);
            for (int column = 0; column < 3; column++) {
                int left = x + (column == 0 ? 0 : column == 1 ? bx : w - bx);
                int right = x + (column == 0 ? bx : column == 1 ? w - bx : w);
                if (left < right && top < bottom) {
                    graphics.blit(texture, left, top, right, bottom, uv(column), uv(column + 1), uv(row), uv(row + 1));
                }
            }
        }
    }

    private static float uv(int edge) {
        return switch (edge) {
            case 0 -> 0;
            case 1 -> 0.25f;
            case 2 -> 0.75f;
            default -> 1;
        };
    }
}
