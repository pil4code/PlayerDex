package com.playerdex.tracking;

import java.util.UUID;

public final class PlayerFilter {
    private PlayerFilter() {
    }

    public static boolean isLikelyRealPlayer(UUID id, UUID localPlayerId) {
        // Hypixel's fake player entities typically use non-v4 UUIDs; real accounts
        // normally have v4 UUIDs. This is a heuristic, not proof of account ownership.
        return id != null && id.version() == 4 && !id.equals(localPlayerId);
    }
}
