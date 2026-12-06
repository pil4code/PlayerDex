package com.playerdex.data;

public final class PhotoPaper {
    private PhotoPaper() {}

    public static Layout fit(int width, int height) {
        int margin = Math.max(5, (int) Math.round(Math.min(width, height) * 0.05));
        int caption = Math.max(26, margin * 4);
        return new Layout(width + 2 * margin, height + margin + caption, new Region(margin, margin, width, height));
    }

    public static Region picture(int width, int height, PhotoMetadata metadata) {
        if (metadata == null) return null;
        if (metadata.region() != null && metadata.region().fits(width, height)) return metadata.region();
        if (metadata.aspect() == PhotoAspect.ORIGINAL) return null;
        double aspect = metadata.aspect().ratio();

        // Older captures used a fixed 256:320 paper with a centered 232:246 slot.
        // Only infer coordinates from a known paper layout and declared aspect.
        if (Math.round(width * 1.25) == height) {
            int sceneW = Math.min((int) Math.floor(width * 232.0 / 256), (int) Math.round(width * 246.0 / 256 * aspect));
            int sceneH = Math.min((int) Math.floor(width * 246.0 / 256), (int) Math.round(sceneW / aspect));
            int margin = Math.round(width * 12f / 256);
            var scene = new Region((width - sceneW) / 2, margin + Math.max(0, Math.round(width * 246f / 256) - sceneH) / 2, sceneW, sceneH);
            return scene.fits(width, height) ? scene : null;
        }

        // The 0.0.7 layout sized the paper to the picture but did not save its coordinates.
        // An exact match to that paper formula is required before cropping.
        for (int margin = 5; margin <= Math.max(5, Math.min(width, height) / 18); margin++) {
            int sceneW = width - margin * 2;
            int sceneH = height - margin - Math.max(26, margin * 4);
            if (sceneW < 1 || sceneH < 1 || Math.abs(sceneW - sceneH * aspect) > 6) continue;
            var candidate = fit(sceneW, sceneH);
            if (candidate.width == width && candidate.height == height && candidate.scene.x == margin)
                return candidate.scene;
        }
        return null;
    }

    public static Region cover(Region source, double aspect) {
        int w = Math.max(1, Math.min(source.width, (int) Math.round(source.height * aspect)));
        int h = Math.max(1, Math.min(source.height, (int) Math.round(w / aspect)));
        return new Region(source.x + (source.width - w) / 2, source.y + (source.height - h) / 2, w, h);
    }

    public record Layout(int width, int height, Region scene) {}
    public record Region(int x, int y, int width, int height) {
        public boolean fits(int w, int h) {
            return x >= 0 && y >= 0 && width > 0 && height > 0 && (long) x + width <= w && (long) y + height <= h;
        }
    }
}
