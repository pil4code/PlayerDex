package com.playerdex.screen;

import com.playerdex.data.DexStore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;

public final class BookEffects {
    private static final long TURN_LENGTH = 305_000_000;
    private final DexStore dex;
    private long startedAt;
    private int direction;
    private long selectedAt;

    BookEffects(DexStore dex) {
        this.dex = dex;
    }

    public static void play(Minecraft client, DexStore dex, SoundEvent sound, float pitch) {
        if (dex.collectionSettings().uiEffects()) {
            client.getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, 0.28f));
        }
    }

    void turn(Minecraft client, int direction) {
        if (dex.collectionSettings().uiEffects()) {
            startedAt = System.nanoTime();
            this.direction = direction;
            play(client, dex, SoundEvents.BOOK_PAGE_TURN, 1.12f);
        }
    }

    void draw(GuiGraphicsExtractor graphics, BookLayout layout) {
        if (!dex.collectionSettings().uiEffects() || direction == 0) {
            return;
        }
        double progress = (System.nanoTime() - startedAt) / (double) TURN_LENGTH;
        if (progress >= 1) {
            direction = 0;
            return;
        }
        double angle = Math.PI * progress;
        double fraction = Math.cos(angle) * direction;
        var area = layout.page(fraction > 0);
        int left = area.x(), right = area.right(), top = area.y(), bottom = area.bottom();
        int spine = fraction > 0 ? left : right;
        int extent = (int)(area.width() * fraction);
        int edge = spine + extent;
        int from = Math.min(edge, spine);
        int to = Math.max(edge, spine);
        if (to - from < 1) {
            return;
        }
        graphics.nextStratum();
        graphics.enableScissor(left, top, right, bottom);
        int shadow = (int) (7 + 13 * Math.sin(angle));
        int opacity = (int) (80 * Math.sin(angle));
        for (int offset = 0; offset < shadow; offset++) {
            int x = extent > 0 ? edge + offset : edge - 1 - offset;
            graphics.fill(x, top, x + 1, bottom, ((opacity * (shadow - offset) / shadow) << 24) | 0x614027);
        }
        // A parchment flap keeps the transition in the same GUI pass. The live
        // widgets and the model preview do not need a second rendered texture.
        int lift = (int) (5 * Math.sin(angle));
        graphics.blit(BookTheme.PAGE_TURN, from, top + lift, to, bottom - lift,
                extent > 0 ? 0 : 1, extent > 0 ? 1 : 0, 0, 1);
        graphics.disableScissor();
    }

    void selectionChanged() {
        selectedAt = System.nanoTime();
    }

    int selectionOffset() {
        if (!dex.collectionSettings().uiEffects()) {
            return 0;
        }
        double remaining = Math.max(0, 1 - (System.nanoTime() - selectedAt) / 150_000_000.0);
        return (int) Math.ceil(6 * remaining * remaining);
    }
}
