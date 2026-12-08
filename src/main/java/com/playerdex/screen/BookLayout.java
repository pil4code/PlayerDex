package com.playerdex.screen;

/** Shared GUI-coordinate geometry. The rendered spine is ten pixels on either side of center. */
record BookLayout(Rect cover, Rect left, Rect right, Rect spine) {
    private static final int SPINE_HALF = 10;

    static BookLayout fit(int width, int height) {
        int outerX = width >= 240 ? 35 : 26;
        int coverWidth = Math.min(442, Math.max(40, width - outerX * 2));
        int coverHeight = Math.min(268, Math.max(34, height - 28));
        int x = (width - coverWidth) / 2;
        int y = (height - coverHeight) / 2 + 4;
        int middle = x + coverWidth / 2;
        int pad = coverWidth < 176 ? 5 : 13;
        int spine = SPINE_HALF;
        var cover = new Rect(x, y, coverWidth, coverHeight);
        return new BookLayout(cover,
                new Rect(x + pad, y + 9, middle - spine - 3 - x - pad, coverHeight - 19),
                new Rect(middle + spine + 3, y + 9, cover.right() - pad - middle - spine - 3, coverHeight - 19),
                new Rect(middle - spine, y, spine * 2, coverHeight));
    }

    Rect page(boolean rightPage) { return rightPage ? right : left; }
    Rect body(boolean rightPage) { return page(rightPage).after(15); }

    record Rect(int x, int y, int width, int height) {
        Rect {
            width = Math.max(0, width);
            height = Math.max(0, height);
        }
        int right() { return x + width; }
        int bottom() { return y + height; }
        int midX() { return x + width / 2; }
        Rect after(int offset) { return new Rect(x, y + Math.min(height, offset), width, height - offset); }
        Rect line(int y, int h) { return new Rect(x, y, width, Math.min(h, Math.max(0, bottom() - y))); }
        Rect inset(int pad) { return new Rect(x + pad, y + pad, width - 2 * pad, height - 2 * pad); }
        boolean contains(double px, double py) { return px >= x && px < right() && py >= y && py < bottom(); }
        boolean contains(Rect other) {
            return other.x >= x && other.y >= y && other.right() <= right() && other.bottom() <= bottom();
        }
        boolean overlaps(Rect other) {
            return x < other.right() && right() > other.x && y < other.bottom() && bottom() > other.y;
        }
        Rect column(int index, int count, int gap) {
            int start = x + (width + gap) * index / count;
            int end = x + (width + gap) * (index + 1) / count - gap;
            return new Rect(start, y, end - start, height);
        }
    }
}
