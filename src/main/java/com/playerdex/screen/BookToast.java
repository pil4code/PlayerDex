package com.playerdex.screen;

import com.playerdex.collection.Achievement;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.toasts.Toast;
import net.minecraft.client.gui.components.toasts.ToastManager;
import net.minecraft.network.chat.Component;

import java.util.Locale;

/** A scrap of Book paper with a patch or a gallery stamp. */
public final class BookToast implements Toast {
    private static final Object NEW_ENTRY = new Object();
    private static final long LIFETIME = 5000;
    private final Component title;
    private final Achievement achievement;
    private Component caption;
    java.util.UUID player;
    private boolean changed = true;
    private long shownAt;
    private Visibility visibility = Visibility.SHOW;

    BookToast(Component title, Component caption, Achievement achievement) {
        this.title = title;
        this.caption = caption;
        this.achievement = achievement;
    }

    public static void achievement(Minecraft client, Achievement achievement, Component caption) {
        client.gui.toastManager().addToast(new BookToast(Component.translatable("playerdex.achievement.toast"),
                caption, achievement));
    }

    /** Updates the toast on screen, if there is one, so a busy lobby cannot fill the screen. */
    public static void newEntry(Minecraft client, java.util.UUID player, Component caption) {
        var manager = client.gui.toastManager();
        var open = manager.getToast(BookToast.class, NEW_ENTRY);
        if (open == null) {
            var toast = new BookToast(Component.translatable("playerdex.settings.new_entry"), caption, null);
            toast.player = player;
            manager.addToast(toast);
        } else {
            open.caption = caption;
            open.player = player;
            open.changed = true;
        }
    }

    @Override public Object getToken() { return achievement == null ? NEW_ENTRY : NO_TOKEN; }
    @Override public int width() { return 148; }
    @Override public int height() { return 30; }
    @Override public Visibility getWantedVisibility() { return visibility; }

    @Override public void update(ToastManager manager, long time) {
        if (changed) {
            shownAt = time;
            changed = false;
        }
        visibility = time - shownAt < LIFETIME * manager.getNotificationDisplayTimeMultiplier() ? Visibility.SHOW : Visibility.HIDE;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, Font font, long time) {
        PlayerDexArt.panel(g, BookTheme.CARD_SELECTED, 0, 0, width(), height());
        if (achievement == null && player != null) {
            var connection = Minecraft.getInstance().getConnection();
            var info = connection == null ? null : connection.getPlayerInfo(player);
            net.minecraft.client.gui.components.PlayerFaceExtractor.extractRenderState(g, info == null
                    ? net.minecraft.client.resources.DefaultPlayerSkin.get(player) : info.getSkin(), 7, 7, 16);
        } else if (achievement == null) {
            BookTheme.sprite(g, PlayerDexArt.texture("patch_icon_first_entry"), 7, 7, 16, 16);
        } else {
            BookTheme.sprite(g, PlayerDexArt.texture("patch_" + achievement.shape().name().toLowerCase(Locale.ROOT)), 3, 3, 24, 24);
            BookTheme.sprite(g, PlayerDexArt.texture("patch_icon_" + achievement.icon()), 9, 9, 12, 12);
        }
        TextFit.draw(g, font, title, new BookLayout.Rect(30, 4, width() - 36, 10), false, BookTheme.INK, -1, -1);
        TextFit.draw(g, font, caption, new BookLayout.Rect(30, 15, width() - 36, 10), false, BookTheme.MUTED, -1, -1);
    }
}
