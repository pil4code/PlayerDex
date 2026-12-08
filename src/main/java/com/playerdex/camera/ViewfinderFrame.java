package com.playerdex.camera;

import com.playerdex.data.CameraSettings;
import java.awt.Rectangle;

record ViewfinderFrame(int left, int top, int width, int height, int guiScale) {
    static final int IMAGE_WIDTH = 232;
    static final int IMAGE_HEIGHT = 246;

    static ViewfinderFrame fit(int framebufferWidth, int framebufferHeight, int guiScale) {
        return fit(framebufferWidth, framebufferHeight, guiScale, CameraSettings.MINIMAL_ASPECT);
    }

    static ViewfinderFrame fit(int framebufferWidth, int framebufferHeight, int guiScale, double aspect) {
        return fit(framebufferWidth, framebufferHeight, guiScale, aspect, false);
    }

    static ViewfinderFrame fit(int framebufferWidth, int framebufferHeight, int guiScale, double aspect, boolean handheld) {
        return fit(framebufferWidth, framebufferHeight, guiScale, aspect, handheld, 0);
    }

    static ViewfinderFrame fit(int framebufferWidth, int framebufferHeight, int guiScale, double aspect, boolean handheld,
                               int uiScale) {
        if (guiScale < 1 || framebufferWidth < guiScale || framebufferHeight < guiScale) {
            return null;
        }
        int guiWidth = framebufferWidth / guiScale;
        int guiHeight = framebufferHeight / guiScale;
        // Reserve the top for the eyecup and the right side for the grip. The
        // LCD stays centered on the camera's aim at every supported aspect.
        double maxHeight = guiHeight * (handheld ? 0.58 : 0.76);
        double maxWidth = guiWidth * (handheld ? 0.62 : 0.8);
        double size = uiScale == 0 ? 1 : 0.70 + uiScale * 0.06;
        int step = uiScale == 0 ? 1 : uiScale / gcd(uiScale, guiScale);
        int height = (int) (Math.min(maxHeight, maxWidth / aspect) * size / step) * step;
        int width = (int) Math.round(height * aspect / step) * step;
        return width < 4 || height < 4 ? null
                : new ViewfinderFrame((guiWidth - width) / 2, (guiHeight - height) / 2, width, height, guiScale);
    }

    private static int gcd(int a, int b) {
        while (b != 0) {
            int remainder = a % b;
            a = b;
            b = remainder;
        }
        return a;
    }

    ViewfinderFrame shifted(int x) { return new ViewfinderFrame(left + x, top, width, height, guiScale); }

    int right() {
        return left + width;
    }

    Rectangle framebufferRect() {
        return new Rectangle(left * guiScale, top * guiScale, width * guiScale, height * guiScale);
    }

    int bottom() {
        return top + height;
    }

    boolean contains(double x, double y) {
        return x >= left && x < right() && y >= top && y < bottom();
    }

    int cornerRadius() {
        return Math.min(8, Math.min(width, height) / 4);
    }

    boolean insideAperture(double x, double y) {
        if (!contains(x, y)) {
            return false;
        }
        int radius = cornerRadius();
        double dx = x - Math.clamp(x, left + radius, right() - radius);
        double dy = y - Math.clamp(y, top + radius, bottom() - radius);
        return dx * dx + dy * dy <= radius * radius;
    }

    double centerDistanceSquared(double x, double y) {
        double dx = (x - left - width / 2.0) / width;
        double dy = (y - top - height / 2.0) / height;
        return dx * dx + dy * dy;
    }
}
