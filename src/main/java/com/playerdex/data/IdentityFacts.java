package com.playerdex.data;

import com.google.gson.JsonElement;

// Rank and capes are opaque legacy JSON. Preserve old values through a skin update.
public record IdentityFacts(JsonElement rank, JsonElement capes, String skinTexture, long skinSavedAt,
                            boolean skinSlim) {
    public static final IdentityFacts EMPTY = new IdentityFacts(null, null, null, 0, false);

    public IdentityFacts withSkin(String texture, long time, boolean slim) {
        return new IdentityFacts(rank, capes, texture, time, slim);
    }
}
