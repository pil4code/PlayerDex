package com.playerdex.screen;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;

/** Monochrome masks from the PlayerDex atlas, tinted to match their surface. */
public enum UiIcon {
    HEART, PHOTO, PENCIL, DIAMOND, TAG, LETTERS, CLOCK, SELFIE, GROUP, ASPECT, PLUS, CHECK, LOCK, BOOK, CAMERA, FLAG, STAR, RESET, LEFT, RIGHT, UP, DOWN, SETTINGS, WARNING, CIRCLE, SQUARE, SPARK, TAG_GRID;

    private static final int CELL = 9;
    private static final int COLUMNS = 8;
    private static final int ATLAS_WIDTH = COLUMNS * CELL;
    private static final int ATLAS_HEIGHT = 4 * CELL;
    private static final net.minecraft.resources.Identifier ATLAS = PlayerDexArt.texture("ui_icons");

    public void draw(GuiGraphicsExtractor g, int x, int y, int size, int tint) {
        if (size < 1) return;
        g.blit(RenderPipelines.GUI_TEXTURED, ATLAS, x, y, ordinal() % COLUMNS * CELL, ordinal() / COLUMNS * CELL,
                size, size, CELL, CELL, ATLAS_WIDTH, ATLAS_HEIGHT, tint);
    }

    public net.minecraft.network.chat.Component controlLabel() {
        return net.minecraft.network.chat.Component.translatable(switch (this) {
            case LEFT -> "playerdex.ui.page_previous";
            case RIGHT -> "playerdex.ui.page_next";
            case UP -> "playerdex.ui.scroll_up";
            case DOWN -> "playerdex.ui.scroll_down";
            case RESET -> "controls.reset";
            default -> throw new IllegalStateException("No standalone label for " + this);
        });
    }

    void centered(GuiGraphicsExtractor g, BookLayout.Rect area, int tint) {
        int size = Math.min(CELL, Math.min(area.width(), area.height()));
        draw(g, area.x() + (area.width() - size) / 2, area.y() + (area.height() - size) / 2, size, tint);
    }
}
