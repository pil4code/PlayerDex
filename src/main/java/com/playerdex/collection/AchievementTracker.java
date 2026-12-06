package com.playerdex.collection;

import com.playerdex.data.AchievementLog;
import com.playerdex.data.DexStore;
import com.playerdex.screen.BookEffects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.toasts.SystemToast;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;

public final class AchievementTracker {
    private static final SystemToast.SystemToastId TOAST = new SystemToast.SystemToastId();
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
        evaluatedRevision = revision;
        DexStats stats = DexStats.from(dex);
        long time = System.currentTimeMillis();
        boolean anyUnlocked = false;
        boolean playSound = false;
        for (Achievement achievement : Achievement.DEFINITIONS) {
            if (achievement.progress(stats) == achievement.goal() && log.unlock(achievement.id(), time)) {
                anyUnlocked = true;
                playSound |= dex.notificationsEnabled() && !achievement.silent();
                if (dex.notificationsEnabled() && !achievement.silent() && dex.collectionSettings().achievementToasts()) {
                    SystemToast.add(client.gui.toastManager(), TOAST, Component.translatable("playerdex.achievement.toast"),
                            Component.literal(achievement.name()));
                }
            }
        }
        if (playSound) {
            BookEffects.play(client, dex, SoundEvents.EXPERIENCE_ORB_PICKUP, 1.18f);
        }
        if (anyUnlocked) {
            com.playerdex.data.LocalFiles.submit(() -> { log.save(); return null; });
        }
    }
}
