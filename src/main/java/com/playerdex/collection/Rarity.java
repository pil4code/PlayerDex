package com.playerdex.collection;

public enum Rarity {
    COMMON(0xFF625950),
    UNCOMMON(0xFF376F36),
    RARE(0xFF275988),
    EPIC(0xFF703D82),
    LEGENDARY(0xFF985412);

    private final int color;

    Rarity(int color) {
        this.color = color;
    }

    public String nameText() {
        return com.playerdex.UiText.get("playerdex.rarity." + name().toLowerCase(java.util.Locale.ROOT));
    }

    public int color() {
        return color;
    }
}
