package com.playerdex.screen;

import com.playerdex.DexControls;
import com.playerdex.data.CameraPreferences.Option;
import com.playerdex.data.DexStore;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import java.util.List;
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

    static List<BookLayout.Rect> cards(BookLayout.Rect page) {
        var footer = buttonArea(page);
        int gap = 4;
        int height = Math.max(0, Math.min(57, (footer.y() - page.y() - 3 * gap) / 3));
        int top = page.y() + Math.max(0, (footer.y() - page.y() - gap - (3 * height + 2 * gap)) / 2);
        return java.util.stream.IntStream.range(0, 3)
                .mapToObj(i -> page.line(top + i * (height + gap), height)).toList();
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
        var r = buttonArea(layout.right());
        addRenderableWidget(BookTheme.button(Component.translatable("playerdex.welcome.done"), button -> finish(true), r.x(), r.y(), r.width(), r.height()));
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        BookTheme.book(g, layout);
        var left = layout.left();
        int mark = Math.min(60, Math.min(left.width(), Math.max(0, left.height() - 28)));
        int top = left.y() + Math.max(0, (left.height() - mark - 23) / 2);
        BookTheme.sprite(g, PlayerDexArt.texture("icon"), left.midX() - mark / 2, top, mark, mark);
        TextFit.draw(g, font, title, left.line(top + mark + 5, 14), true, BookTheme.INK, x, y);

        var steps = cards(layout.right());
        drawStep(g, steps.get(0), "book", "patch_icon_first_entry", x, y, controls.book());
        drawStep(g, steps.get(1), "photo", "camera", x, y, controls.viewfinder(), controls.shutter());
        drawStep(g, steps.get(2), "ribbon", "bookmark", x, y);
        super.extractRenderState(g, x, y, delta);
    }

    private void drawStep(GuiGraphicsExtractor g, BookLayout.Rect area, String key, String icon, int x, int y,
                          KeyMapping... bindings) {
        if (area.height() < 16) return;
        PlayerDexArt.panel(g, BookTheme.CARD, area.x(), area.y(), area.width(), area.height());
        var inset = area.inset(4);
        BookTheme.sprite(g, PlayerDexArt.texture(icon), inset.x(), inset.y(), 12, 12);
        var heading = new BookLayout.Rect(inset.x() + 15, inset.y(), inset.width() - 15, 10);
        TextFit.draw(g, font, Component.translatable("playerdex.welcome." + key),
                heading, false, BookTheme.INK, x, y);

        int textTop = inset.y() + 13;
        if (bindings.length > 0) {
            var row = inset.line(textTop, 11);
            if (bindings.length == 1) {
                Keycaps.draw(g, font, bindings[0], row, x, y);
            } else {
                var then = Component.translatable("playerdex.welcome.then");
                int separator = font.width(then) + 8;
                var first = Keycaps.name(bindings[0]);
                var second = Keycaps.name(bindings[1]);
                int space = Math.max(0, row.width() - separator);
                int firstWidth = Math.min(Keycaps.width(font, first),
                        Math.max(space / 2, space - Keycaps.width(font, second)));
                int middle = row.x() + firstWidth;
                Keycaps.draw(g, font, bindings[0], new BookLayout.Rect(row.x(), row.y(), firstWidth, row.height()), x, y);
                TextFit.draw(g, font, then, new BookLayout.Rect(middle, row.y(), separator, row.height()),
                        true, BookTheme.MUTED, x, y);
                Keycaps.draw(g, font, bindings[1], new BookLayout.Rect(middle + separator, row.y(),
                        space - firstWidth, row.height()), x, y);
            }
            textTop += 12;
        }
        var description = Component.translatable("playerdex.welcome." + key + "_body");
        var lines = TextFit.captionLines(description.getString(), inset.width(), textTop + 19 <= inset.bottom(), font::width);
        for (int i = 0; i < lines.size(); i++) {
            TextFit.draw(g, font, lines.get(i), inset.line(textTop + i * 9, 9), false, BookTheme.MUTED, x, y);
        }
        if (area.contains(x, y)) g.setTooltipForNextFrame(description, x, y);
    }

    private void finish(boolean openBook) {
        if (!preview) dex.updateCameraPreferences(dex.cameraSettings().preferences().with(Option.WELCOME_SEEN, "on"));
        minecraft.setScreenAndShow(!openBook ? parent : book instanceof WelcomeScreen welcome ? welcome.book : book);
    }

    /** Escape skips the welcome. Someone who pressed the Book key still gets the Book. */
    @Override public void onClose() { finish(parent == null); }
    @Override public boolean isPauseScreen() { return false; }
}
