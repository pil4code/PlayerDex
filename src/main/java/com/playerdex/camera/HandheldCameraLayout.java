package com.playerdex.camera;

import com.playerdex.screen.PlayerDexArt;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Positions the camera shell around the existing framebuffer aperture. */
record HandheldCameraLayout(ViewfinderFrame screen, double scale) {
    private static final int ART_WIDTH = 880;
    private static final int ART_HEIGHT = 555;
    private static final int LCD_LEFT = 68;
    private static final int LCD_TOP = 128;
    private static final int LCD_RIGHT = 708;
    private static final int LCD_BOTTOM = 488;
    private static final int GRIP_START = 242;
    private static final int GRIP_END = 286;

    HandheldCameraLayout(ViewfinderFrame screen) {
        this(screen, Math.min(screen.width() / (double) (LCD_RIGHT - LCD_LEFT),
                screen.height() / (double) (LCD_BOTTOM - LCD_TOP)));
    }

    int x(int sourceX) {
        if (sourceX <= LCD_LEFT) {
            return screen.left() - pixels(LCD_LEFT - sourceX);
        }
        if (sourceX >= LCD_RIGHT) {
            return screen.right() + pixels(sourceX - LCD_RIGHT);
        }
        return screen.left() + (sourceX - LCD_LEFT) * screen.width() / (LCD_RIGHT - LCD_LEFT);
    }

    int y(int sourceY) {
        if (sourceY <= LCD_TOP) {
            return screen.top() - pixels(LCD_TOP - sourceY);
        }
        if (sourceY >= LCD_BOTTOM) {
            return screen.bottom() + pixels(sourceY - LCD_BOTTOM);
        }
        if (sourceY <= GRIP_START) {
            return screen.top() + pixels(sourceY - LCD_TOP);
        }
        if (sourceY >= GRIP_END) {
            return screen.bottom() - pixels(LCD_BOTTOM - sourceY);
        }
        int top = screen.top() + pixels(GRIP_START - LCD_TOP);
        int bottom = screen.bottom() - pixels(LCD_BOTTOM - GRIP_END);
        return top + (sourceY - GRIP_START) * (bottom - top) / (GRIP_END - GRIP_START);
    }

    int pixels(int length) {
        return (int) Math.round(length * scale);
    }

    int slotX() {
        return x(365);
    }

    int slotY() {
        return y(526);
    }

    void draw(GuiGraphicsExtractor graphics) {
        // The aperture itself is never textured. The surrounding slices reach
        // the same pixel edges the world crop and player visibility checks use.
        section(graphics, 0, 0, LCD_LEFT, LCD_TOP);
        section(graphics, LCD_LEFT, 0, LCD_RIGHT, LCD_TOP);
        section(graphics, LCD_RIGHT, 0, ART_WIDTH, LCD_TOP);
        side(graphics, 0, LCD_LEFT);
        side(graphics, LCD_RIGHT, ART_WIDTH);
        section(graphics, 0, LCD_BOTTOM, LCD_LEFT, ART_HEIGHT);
        section(graphics, LCD_LEFT, LCD_BOTTOM, LCD_RIGHT, ART_HEIGHT);
        section(graphics, LCD_RIGHT, LCD_BOTTOM, ART_WIDTH, ART_HEIGHT);
    }

    private void side(GuiGraphicsExtractor graphics, int left, int right) {
        // Tile the grip extension. The texture, status LCD, and physical
        // controls stay proportional even on a portrait camera.
        section(graphics, left, LCD_TOP, right, GRIP_START);
        int top = y(GRIP_START);
        int bottom = y(GRIP_END);
        int seam = Math.min(bottom, top + pixels(GRIP_END - GRIP_START));
        patch(graphics, left, right, top, seam, GRIP_START, GRIP_END);
        int repeatFrom = 272;
        int stride = Math.max(1, pixels(GRIP_END - repeatFrom));
        for (int at = seam; at < bottom; at += stride) {
            int length = Math.min(stride, bottom - at);
            float end = repeatFrom + (GRIP_END - repeatFrom) * length / (float) stride;
            patch(graphics, left, right, at, at + length, repeatFrom, end);
        }
        section(graphics, left, GRIP_END, right, LCD_BOTTOM);
    }

    private void section(GuiGraphicsExtractor graphics, int x0, int y0, int x1, int y1) {
        patch(graphics, x0, x1, y(y0), y(y1), y0, y1);
    }

    private void patch(GuiGraphicsExtractor graphics, int x0, int x1, int top, int bottom, float y0, float y1) {
        int left = x(x0);
        int right = x(x1);
        if (left < right && top < bottom) {
            graphics.blit(PlayerDexArt.CAMERA_BACK, left, top, right, bottom,
                    x0 / (float) ART_WIDTH, x1 / (float) ART_WIDTH, y0 / ART_HEIGHT, y1 / ART_HEIGHT);
        }
    }
}
