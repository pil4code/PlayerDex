package com.playerdex.camera;

final class CameraZoom {
    private static final double STEP = 1.25;
    private static final double EASE_NANOS = 85_000_000.0;

    private double target = 1;
    private double value = 1;
    private long updatedAt;

    static double fovAtZoom(double normalFov, double magnification) {
        return Math.toDegrees(2 * Math.atan(halfAngleTangent(normalFov) / Math.max(1, magnification)));
    }

    static double effectiveZoom(double baseFov, double renderedFov) {
        return Math.max(1, halfAngleTangent(baseFov) / halfAngleTangent(renderedFov));
    }

    private static double halfAngleTangent(double fov) {
        return Math.tan(Math.toRadians(Math.clamp(fov, 0.01, 179)) / 2);
    }

    void reset(long now) {
        target = 1;
        value = 1;
        updatedAt = now;
    }

    void adjust(int direction, long now, double maximum) {
        sample(now);
        target = Math.clamp(target * Math.pow(STEP, direction), 1, maximum);
    }

    double sample(long now) {
        double elapsed = Math.max(0, now - updatedAt);
        value += (target - value) * -Math.expm1(-elapsed / EASE_NANOS);
        if (Math.abs(target - value) < 0.005) {
            value = target;
        }
        updatedAt = now;
        return value;
    }
}
