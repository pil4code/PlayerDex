package com.playerdex.screen;

import com.playerdex.screen.BookLayout.Rect;

record CameraShortcutLayout(Placement placement, Rect bounds, int unit) {
    private static final int EDGE = 1;
    private static final int HOVER_ROOM = 6;
    private static final int BODY_PERCENT = 25;
    private static final int BODY_MIN = 40;
    private static final int BOOK_SHADOW = 12;
    private static final int TAB_HEIGHT_ABOVE_BOOK = 16;
    private static final int MINI_MAX = 34;
    private static final int MINI_MIN = 13;

    enum Placement { BOTTOM, TOP, MINI, OFF }

    static CameraShortcutLayout fit(BookLayout layout, int width, int height, String choice, int uiScale) {
        if (choice.equals("off")) return new CameraShortcutLayout(Placement.OFF, new Rect(0, 0, 0, 0), 1);
        var cover = layout.cover();
        int unit = Math.clamp(uiScale == 0 ? width / 500 : uiScale, 1, 3);
        int body = Math.max(BODY_MIN, cover.height() * BODY_PERCENT / 100);
        int nominal = body / unit * unit;
        int pocketHeight = Math.max(BODY_MIN, nominal) + unit * 7 + HOVER_ROOM;
        int maxWidth = width - EDGE * 2;
        int desiredWidth = Math.min(maxWidth, body * 4 / unit * unit);
        if (!choice.equals("mini") && desiredWidth >= 96) {
            int center = layout.right().midX();
            int x = Math.clamp(center - desiredWidth / 2, EDGE, width - EDGE - desiredWidth);
            if (height - EDGE - pocketHeight >= cover.bottom() + BOOK_SHADOW + EDGE) {
                return new CameraShortcutLayout(Placement.BOTTOM,
                        new Rect(x, height - EDGE - pocketHeight, desiredWidth, pocketHeight), unit);
            }
            if (EDGE + pocketHeight <= cover.y() - TAB_HEIGHT_ABOVE_BOOK - EDGE) {
                return new CameraShortcutLayout(Placement.TOP, new Rect(x, EDGE, desiredWidth, pocketHeight), unit);
            }
        }
        int free = width - cover.right() - EDGE;
        int size = Math.min(MINI_MAX, Math.min(free, cover.height() - 24));
        if (size < MINI_MIN) return new CameraShortcutLayout(Placement.OFF, new Rect(0, 0, 0, 0), unit);
        int y = Math.min(cover.bottom() - size, cover.y() + cover.height() / 2 - 9);
        return new CameraShortcutLayout(Placement.MINI, new Rect(cover.right(), y, size, size + HOVER_ROOM), 1);
    }

    boolean pocket() { return placement == Placement.TOP || placement == Placement.BOTTOM; }

    Rect body() {
        if (!pocket()) return new Rect(bounds.x() + 2, bounds.y() + 7, bounds.width() - 4, bounds.height() - 9);
        return new Rect(bounds.x() + 4, bounds.y() + HOVER_ROOM, bounds.width() - 8,
                bounds.height() - HOVER_ROOM - 5 * unit);
    }

    boolean hit(double x, double y) {
        if (!bounds.contains(x, y) || placement == Placement.OFF) return false;
        double localY = placement == Placement.TOP ? bounds.bottom() - 1 - (y - bounds.y()) : y;
        var body = body();
        if (!pocket()) return body.contains(x, y) || x < bounds.x() + 7 && y < bounds.y() + 10;
        double fraction = (x - body.x()) / body.width();
        if (localY >= body.bottom() - 4 * unit) return x >= bounds.x() + 2 && x < bounds.right() - 2;
        if (!body.contains(x, localY)) return false;
        double edge = (localY - body.y()) / body.height();
        return edge >= 0.51 && fraction >= 0.025 && fraction <= 0.975
                || edge >= 0.04 && fraction > 0.35 && fraction < 0.56
                || edge >= 0.29 && fraction > 0.62 && fraction < 0.90;
    }
}
