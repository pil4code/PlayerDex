package com.playerdex.screen;

import com.playerdex.screen.BookLayout.Rect;

record CameraShortcutLayout(Placement placement, Rect bounds, int unit) {
    private static final int EDGE = 1;
    private static final int HOVER_ROOM = 6;
    private static final int BODY_PERCENT = 25;
    private static final int BODY_MIN = 26;
    private static final int WIDTH_MIN = 88;
    private static final int BOOK_SHADOW = 12;
    private static final int TAB_HEIGHT_ABOVE_BOOK = 16;
    private static final int MINI_MAX = 34;
    private static final int MINI_MIN = 13;

    enum Placement { BOTTOM, TOP, MINI, OFF }

    static CameraShortcutLayout fit(BookLayout layout, int width, int height, String choice, int uiScale) {
        if (choice.equals("off")) return new CameraShortcutLayout(Placement.OFF, new Rect(0, 0, 0, 0), 1);
        var cover = layout.cover();
        int unit = Math.clamp(uiScale == 0 ? width / 500 : uiScale, 1, 3);
        int nominal = Math.max(BODY_MIN, cover.height() * BODY_PERCENT / 100);
        int bottomRoom = height - cover.bottom() - BOOK_SHADOW - 2 * EDGE;
        int topRoom = cover.y() - TAB_HEIGHT_ABOVE_BOOK - 2 * EDGE;
        if (!choice.equals("mini") && width >= WIDTH_MIN + EDGE * 2) {
            // Keep controls pixel-aligned while sizing down to the available height.
            int minBody = (BODY_MIN + unit - 1) / unit * unit;
            int hardware = unit * 7 + HOVER_ROOM;
            var placement = bottomRoom >= minBody + hardware ? Placement.BOTTOM : Placement.TOP;
            int room = placement == Placement.BOTTOM ? bottomRoom : topRoom;
            int body = Math.min(nominal, room - hardware) / unit * unit;
            if (body >= minBody) {
                int widthLimit = (width - EDGE * 2) / unit * unit;
                int pocketWidth = Math.min(widthLimit, body * 4);
                int pocketHeight = body + hardware;
                int x = Math.clamp(layout.right().midX() - pocketWidth / 2, EDGE, width - EDGE - pocketWidth);
                int y = placement == Placement.TOP ? EDGE : height - EDGE - pocketHeight;
                return new CameraShortcutLayout(placement, new Rect(x, y, pocketWidth, pocketHeight), unit);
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
