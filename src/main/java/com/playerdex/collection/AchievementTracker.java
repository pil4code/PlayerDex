package com.playerdex.collection;

import com.playerdex.data.AchievementLog;
import com.playerdex.data.DexStore;
import com.playerdex.screen.BookEffects;
import com.playerdex.screen.BookToast;
import net.minecraft.network.chat.Component;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvents;

public final class AchievementTracker {
    private final DexStore dex;
    private final AchievementLog log;
    private long evaluatedRevision = -1;

    public AchievementTracker(DexStore dex, AchievementLog log) {
        this.dex = dex;
        this.log = log;
    }

    public void evaluateChanges(Minecraft client) {
        long revision = dex.collectionRevision();
        if (revision == evaluatedRevision || client.player == null) {
            return;
        }
        // The raised camera hides toasts while their timers run. Wait until the player can see them.
        var camera = com.playerdex.PlayerDexClient.camera();
        if (camera != null && camera.active(client)) return;
        evaluatedRevision = revision;
        DexStats stats = DexStats.from(dex);
        long time = System.currentTimeMillis();
        boolean anyUnlocked = false;
        var toasts = new java.util.ArrayList<Achievement>();
        boolean playSound = false;
        for (Achievement achievement : Achievement.DEFINITIONS) {
            if (achievement.progress(stats) == achievement.goal() && log.unlock(achievement.id(), time)) {
                anyUnlocked = true;
                if (dex.notificationsEnabled() && !achievement.silent() && dex.collectionSettings().achievementToasts()) {
                    playSound = true;
                    toasts.add(achievement);
                }
            }
        }
        // A single photo can earn several patches. Do not cover the screen with them.
        if (toasts.size() > 2) BookToast.achievement(client, toasts.getFirst(), Component.translatable(
                "playerdex.settings.new_entry_more", toasts.getFirst().name(), com.playerdex.UiText.number(toasts.size() - 1)));
        else toasts.forEach(item -> BookToast.achievement(client, item, Component.literal(item.name())));
        if (playSound) {
            BookEffects.play(client, dex, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.18f);
        }
        if (anyUnlocked) {
            com.playerdex.data.LocalFiles.submit(() -> { log.save(); return null; });
        }
    }
}
