package com.playerdex.screen;

import com.playerdex.DexControls;
import com.playerdex.data.CameraPreferences.Option;
import com.playerdex.data.DexStore;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

public final class WelcomeScreen extends Screen {
    private final Screen parent;
    private final Screen book;
    private final DexStore dex;
    private final DexControls controls;
    private final boolean preview;
    private BookLayout layout;

    static BookLayout.Rect buttonArea(BookLayout.Rect body) {
        int height = Math.min(body.height(), 16);
        return body.line(body.bottom() - height, height);
    }

    public WelcomeScreen(Screen parent, Screen book, DexStore dex, DexControls controls) {
        this(parent, book, dex, controls, false);
    }

    WelcomeScreen(Screen parent, Screen book, DexStore dex, DexControls controls, boolean preview) {
        super(Component.translatable("playerdex.welcome.title"));
        this.parent = parent;
        this.book = book;
        this.dex = dex;
        this.controls = controls;
        this.preview = preview;
    }

    @Override protected void init() {
        layout = BookLayout.fit(width, height);
        var r = buttonArea(layout.body(true));
        addRenderableWidget(BookTheme.button(Component.translatable("playerdex.welcome.done"), button -> {
            if (!preview) dex.updateCameraPreferences(dex.cameraSettings().preferences().with(Option.WELCOME_SEEN, "on"));
            minecraft.setScreenAndShow(book instanceof WelcomeScreen welcome ? welcome.book : book);
        }, r.x(), r.y(), r.width(), r.height()));
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        BookTheme.book(g, layout);
        var left = layout.left();
        var right = layout.right();
        TextFit.draw(g, font, title, left.line(left.y(), 12), false, BookTheme.INK, x, y);
        var first = layout.body(false);
        var second = layout.body(true);
        drawStep(g, first, "book", 0, first.height() / 2, controls.book().getTranslatedKeyMessage());
        drawStep(g, first, "photo", first.height() / 2, first.height() / 2,
                controls.viewfinder().getTranslatedKeyMessage(), controls.shutter().getTranslatedKeyMessage());
        drawStep(g, second, "ribbon", 0, Math.max(0, second.height() - 20));
        super.extractRenderState(g, x, y, delta);
    }

    private void drawStep(GuiGraphicsExtractor g, BookLayout.Rect area, String key, int offset, int room, Object... args) {
        int y = area.y() + offset;
        TextFit.draw(g, font, Component.translatable("playerdex.welcome." + key),
                area.line(y, 12), false, BookTheme.INK, -1, -1);
        for (var line : font.split(Component.translatable("playerdex.welcome." + key + "_body", args), Math.max(1, area.width()))) {
            y += 10;
            if (y + font.lineHeight > area.y() + offset + room) break;
            g.text(font, line, area.x(), y + 2, BookTheme.MUTED, false);
        }
    }

    @Override public void onClose() { minecraft.setScreenAndShow(parent); }
    @Override public boolean isPauseScreen() { return false; }
}
