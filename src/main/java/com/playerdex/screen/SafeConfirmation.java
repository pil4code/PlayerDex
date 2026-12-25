package com.playerdex.screen;

import com.playerdex.screen.BookLayout.Rect;
import it.unimi.dsi.fastutil.booleans.BooleanConsumer;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

final class SafeConfirmation extends Screen {
    /** The dialog can open with its confirm button under the mouse. A double-click must not confirm it. */
    static final int DELAY_TICKS = 20;
    private final Screen parent;
    private final BooleanConsumer action;
    private final Component message;
    private final Component confirm;
    private Rect panel;
    private List<FormattedCharSequence> lines = List.of();
    private Button cancel;
    private Button accept;
    private int age;

    SafeConfirmation(Screen parent, BooleanConsumer action, Component title, Component message, Component confirm) {
        super(title);
        this.parent = parent;
        this.action = action;
        this.message = message;
        this.confirm = confirm;
    }

    static Rect panel(int width, int height, int textHeight) {
        int w = Math.min(248, width * 3 / 4);
        int h = Math.min(Math.max(0, height - 12), 58 + textHeight);
        return new Rect((width - w) / 2, (height - h) / 2, w, h);
    }

    static Rect buttonArea(Rect panel, int index) {
        return panel.inset(10).line(panel.bottom() - 28, 16).column(index, 2, 6);
    }

    @Override protected void init() {
        if (parent.width != width || parent.height != height) parent.resize(width, height);
        var measure = panel(width, height, 0);
        lines = font.split(message, Math.max(1, measure.width() - 24));
        panel = panel(width, height, lines.size() * (font.lineHeight + 2));
        accept = button(confirm, 0, true);
        accept.active = age >= DELAY_TICKS;
        cancel = button(Component.translatable("gui.cancel"), 1, false);
    }

    private Button button(Component label, int index, boolean accepted) {
        var area = buttonArea(panel, index);
        return addRenderableWidget(BookTheme.button(label, ignored -> action.accept(accepted),
                area.x(), area.y(), area.width(), area.height()));
    }

    @Override public void tick() {
        if (age < DELAY_TICKS && ++age == DELAY_TICKS) accept.active = true;
    }

    @Override protected void setInitialFocus() { setInitialFocus(cancel); }
    @Override public void onClose() { action.accept(false); }
    @Override public boolean isPauseScreen() { return false; }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        parent.extractRenderState(g, -1, -1, delta);
        g.nextStratum();
        g.fill(0, 0, width, height, 0x991A120E);
        PlayerDexArt.panel(g, BookTheme.CARD_SELECTED, panel.x(), panel.y(), panel.width(), panel.height());
        var titleArea = panel.inset(12);
        TextFit.draw(g, font, title, titleArea.line(titleArea.y(), 12), true, BookTheme.INK, x, y);
        int top = panel.y() + 28;
        for (var line : lines) {
            if (top + font.lineHeight > panel.bottom() - 30) break;
            g.text(font, line, panel.midX() - font.width(line) / 2, top, BookTheme.MUTED, false);
            top += font.lineHeight + 2;
        }
        super.extractRenderState(g, x, y, delta);
    }

    @Override public void removed() {
        // The background screen may have lazily reopened textures while the dialog was visible.
        parent.removed();
    }
}
