package com.playerdex.data;

import java.awt.Dimension;

public enum PhotoQuality {
    LOW("playerdex.ui.low", 246),
    MEDIUM("playerdex.ui.medium", 640),
    HIGH("playerdex.ui.high", 1024),
    ULTRA("playerdex.ui.ultra", 1536),
    NATIVE("playerdex.ui.native", 2048);

    private final String label;
    private final int longEdge;

    PhotoQuality(String label, int longEdge) {
        this.label = label;
        this.longEdge = longEdge;
    }

    public String label() {
        return com.playerdex.UiText.get(label);
    }

    public int longEdge() {
        return longEdge;
    }

    public Dimension sceneSize(int width, int height) {
        double scale = Math.min(1, longEdge / (double) Math.max(width, height));
        return new Dimension(Math.max(1, (int) Math.round(width * scale)),
                Math.max(1, (int) Math.round(height * scale)));
    }

    public String estimate() {
        double maxPngMiB = Math.pow(longEdge * 1.11, 2) * 1.25 * 3 / (1024 * 1024);
        return com.playerdex.UiText.get("playerdex.photo.quality_estimate", com.playerdex.UiText.number(longEdge),
                String.format(com.playerdex.UiText.locale(), "%.1f", maxPngMiB));
    }
}
