package com.playerdex.tracking;

import java.time.Duration;

final class SightingCooldown {
    static final long COOLDOWN_MILLIS = Duration.ofSeconds(30).toMillis();

    private SightingCooldown() {
    }

    static boolean isNewEncounter(long lastSeen, long now, boolean presentLastScan) {
        return !presentLastScan && now >= lastSeen && now - lastSeen >= COOLDOWN_MILLIS;
    }
}
