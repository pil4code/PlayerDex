package com.playerdex.screen;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.network.chat.Component;

public final class BookToast implements Toast {
    public enum Kind {
        ENTRY("playerdex.settings.new_entry", "patch_icon_first_entry"),
        ACHIEVEMENT("playerdex.achievement.toast", "patch_icon_dex_master");

        private final Component title;
        private final String art;

        Kind(String title, String art) {
            this.title = Component.translatable(title);
            this.art = art;
        }
    }

    private final Kind kind;
    private Component caption;
    private Visibility visibility = Visibility.SHOW;
    private long changedAt;
    private boolean refreshed = true;

    public BookToast(Kind kind, Component caption) {
        this.kind = kind;
        this.caption = caption;
    }

    public static void show(ToastManager manager, Kind kind, Component caption) {
        BookToast toast = manager.getToast(BookToast.class, kind);
        if (toast == null) {
            manager.addToast(new BookToast(kind, caption));
        } else {
            toast.caption = caption;
            toast.refreshed = true;
        }
    }

    @Override public Object getToken() { return kind; }
    @Override public int width() { return 148; }
    @Override public int height() { return 30; }
    @Override public Visibility getWantedVisibility() { return visibility; }
    @Override public void update(ToastManager manager, long elapsed) {
        if (refreshed) {
            changedAt = elapsed;
            refreshed = false;
        }
        visibility = elapsed - changedAt >= 2600 * manager.getNotificationDisplayTimeMultiplier()
                ? Visibility.HIDE : Visibility.SHOW;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, Font font, long elapsed) {
        PlayerDexArt.panel(g, BookTheme.CARD_SELECTED, 0, 0, width(), height());
        BookTheme.sprite(g, PlayerDexArt.texture(kind.art), 7, 7, 16, 16);
        TextFit.draw(g, font, kind.title, new BookLayout.Rect(29, 4, width() - 36, 10), false, BookTheme.INK, -1, -1);
        TextFit.draw(g, font, caption, new BookLayout.Rect(29, 15, width() - 36, 10), false, BookTheme.MUTED, -1, -1);
    }
}
