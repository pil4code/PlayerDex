package com.playerdex.data;

/** Film styles that are developed into a photo when it is taken. */
public enum PhotoLook {
    NATURAL, WARM, FADED, MONO;

    public String label() {
        return com.playerdex.UiText.get("playerdex.look." + name().toLowerCase(java.util.Locale.ROOT));
    }

    /** Develops a row of opaque pixels in place. */
    public void develop(int[] pixels) {
        if (this == NATURAL) return;
        for (int i = 0; i < pixels.length; i++) pixels[i] = develop(pixels[i]);
    }

    int develop(int pixel) {
        int red = (pixel >>> 16) & 255, green = (pixel >>> 8) & 255, blue = pixel & 255;
        double grey = 0.299 * red + 0.587 * green + 0.114 * blue;
        return switch (this) {
            case NATURAL -> pixel;
            case WARM -> pack(red * 1.08 + 10, green * 1.01 + 3, blue * 0.82);
            // Less color, and blacks that never get fully dark, like an old print.
            case FADED -> pack(46 + 0.78 * mix(red, grey), 42 + 0.77 * mix(green, grey), 40 + 0.72 * mix(blue, grey));
            case MONO -> {
                double contrast = (grey - 128) * 1.12 + 128;
                yield pack(contrast, contrast, contrast);
            }
        };
    }

    private static double mix(int channel, double grey) { return channel * 0.62 + grey * 0.38; }

    private static int pack(double red, double green, double blue) {
        return 0xFF000000 | channel(red) << 16 | channel(green) << 8 | channel(blue);
    }

    private static int channel(double value) { return (int) Math.clamp(Math.round(value), 0, 255); }
}
