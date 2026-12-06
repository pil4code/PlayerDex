package com.playerdex.data;

public enum PhotoDisplayQuality {
    ORIGINAL(Integer.MAX_VALUE), BALANCED(1080), PERFORMANCE(512);

    public static final int MIN_PREVIEW_EDGE = 128;
    private static final int MAX_PREVIEW_EDGE = 768;
    private final int cap;

    PhotoDisplayQuality(int cap) { this.cap = cap; }

    public int edge(boolean viewer, int pixels) {
        return viewer ? cap : Math.min(cap, Math.clamp(pixels, MIN_PREVIEW_EDGE, MAX_PREVIEW_EDGE));
    }

    public static PhotoDisplayQuality from(CameraPreferences preferences) {
        return valueOf(preferences.get(CameraPreferences.Option.DISPLAY_QUALITY).toUpperCase(java.util.Locale.ROOT));
    }
}
