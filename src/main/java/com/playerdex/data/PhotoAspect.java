package com.playerdex.data;

public enum PhotoAspect {
    WIDE("playerdex.ui.wide_16_9", 16.0 / 9),
    CLASSIC("playerdex.ui.classic_3_2", 1.5),
    STANDARD("playerdex.ui.standard_4_3", 4.0 / 3),
    SQUARE("playerdex.ui.square_1_1", 1),
    PORTRAIT("playerdex.ui.portrait_3_4", 0.75),
    ORIGINAL("playerdex.ui.original", 232.0 / 246);

    private final String label;
    private final double ratio;

    PhotoAspect(String label, double ratio) {
        this.label = label;
        this.ratio = ratio;
    }

    public String label() {
        return com.playerdex.UiText.get(label);
    }

    public double ratio() {
        return ratio;
    }

    static PhotoAspect fromLegacy(Double ratio) {
        if (ratio == null || !Double.isFinite(ratio) || ratio == ORIGINAL.ratio) {
            return WIDE;
        }
        PhotoAspect nearest = WIDE;
        for (var aspect : values()) {
            if (aspect != ORIGINAL && Math.abs(aspect.ratio - ratio) < Math.abs(nearest.ratio - ratio)) {
                nearest = aspect;
            }
        }
        return nearest;
    }
}
