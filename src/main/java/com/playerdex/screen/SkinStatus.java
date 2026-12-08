package com.playerdex.screen;

import com.playerdex.UiText;
import com.playerdex.skin.SkinFetchQueue;
import net.minecraft.network.chat.Component;

final class SkinStatus {
    private SkinStatus() {}

    static Component label(SkinFetchQueue.Progress progress) {
        if (progress.state() == SkinFetchQueue.State.BACKOFF) {
            return Component.translatable("playerdex.skin.status.BACKOFF", UiText.number(progress.retrySeconds()));
        }
        return Component.translatable("playerdex.skin.status." + progress.state().name(),
                UiText.number(progress.done()), UiText.number(progress.total()), UiText.number(progress.unavailable()));
    }
}
