package com.playerdex.camera;

record CameraBounds(int x, int y, int width, int height) {
    int right() { return x + width; }
    int bottom() { return y + height; }
    int midX() { return x + width / 2; }
    int midY() { return y + height / 2; }

    CameraBounds inset(int pixels) {
        return new CameraBounds(x + pixels, y + pixels, width - pixels * 2, height - pixels * 2);
    }

    boolean contains(double px, double py) {
        return px >= x && px < right() && py >= y && py < bottom();
    }

    boolean contains(CameraBounds other) {
        return other.width > 0 && other.height > 0 && other.x >= x && other.y >= y
                && other.right() <= right() && other.bottom() <= bottom();
    }

    boolean overlaps(CameraBounds other) {
        return x < other.right() && other.x < right() && y < other.bottom() && other.y < bottom();
    }
}
