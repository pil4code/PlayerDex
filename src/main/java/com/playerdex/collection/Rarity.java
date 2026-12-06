package com.playerdex.collection;

public enum Rarity {
    COMMON(0xFF625950, "●"),
    UNCOMMON(0xFF376F36, "■"),
    RARE(0xFF275988, "◆"),
    EPIC(0xFF703D82, "★"),
    LEGENDARY(0xFF985412, "✦");

    private final int color;
    private final String symbol;

    Rarity(int color, String symbol) {
        this.color = color;
        this.symbol = symbol;
    }

    public String symbol() { return symbol; }
    public String label() { return symbol + " " + nameText(); }
    public String nameText() {
        return com.playerdex.UiText.get("playerdex.rarity." + name().toLowerCase(java.util.Locale.ROOT));
    }

    public int color() {
        return color;
    }
}
