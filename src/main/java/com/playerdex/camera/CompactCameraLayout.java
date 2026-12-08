package com.playerdex.camera;

import com.playerdex.data.CameraPreferences.CompactSize;
import java.util.ArrayList;
import java.util.List;

record CompactCameraLayout(ViewfinderFrame frame, CameraBounds body, CameraBounds shutter, CameraBounds strip,
                           CameraBounds readout, CameraBounds film, CameraBounds credit,
                           List<CameraBounds> buttons, StripMode mode) {
    private static final int BUTTONS = 7;
    private static final int FULL_READOUT = 55;
    private static final int ICON_READOUT = 23;
    private static final int FILM = 27;

    static CompactCameraLayout fit(int pixelWidth, int pixelHeight, int guiScale, double aspect,
                                   int cameraScale, CompactSize size) {
        if (guiScale < 1 || pixelWidth < guiScale || pixelHeight < guiScale) return null;
        int width = pixelWidth / guiScale;
        int height = pixelHeight / guiScale;
        int maxWidth = width * 60 / 100;
        int maxHeight = height * size.bodyPercent() / 100;
        int buttonLimit = (maxHeight - Math.max(8, maxHeight / 3)) / 3;
        int desired = 20 + Math.max(0, cameraScale - 1) * 2;
        int button = Math.min(desired, Math.min(maxWidth / 5, buttonLimit));
        while (4 * button + 3 * gap(button) + 2 * rim(button, cameraScale) > maxWidth && button >= 3) button--;
        if (button < 3) {
            return null;
        }
        int gap = gap(button);
        int rim = rim(button, cameraScale);
        int raised = Math.max(6, button / 2);
        int step = button + gap;
        int minWidth = 4 * step - gap + 2 * rim;
        // Try one row before reserving height for two. The aperture drives the
        // body width, including on portrait shots where the strip reflows first.
        for (int rows = 1; rows <= 2; rows++) {
            int stripHeight = rows * step + gap;
            int windowLimit = maxHeight - raised - rim - stripHeight;
            int windowHeight = (int) Math.min(Math.min(height * size.windowPercent() / 100.0, windowLimit),
                    (maxWidth - 2 * rim) / aspect);
            int windowWidth = (int) Math.round(windowHeight * aspect);
            if (windowWidth < 4 || windowHeight < 4) {
                return null;
            }
            int bodyWidth = Math.max(minWidth, windowWidth + 2 * rim);
            int usableWidth = bodyWidth - rim * 2;
            StripMode mode = reflow(usableWidth, button, gap);
            if (rows == 1 && mode == StripMode.TWO_ROWS) {
                continue;
            }
            int totalHeight = raised + rim + windowHeight + stripHeight;
            int top = Math.clamp(Math.round(height * 0.55f) - totalHeight / 2, 0, height - totalHeight);
            int left = (width - bodyWidth) / 2;
            var frame = new ViewfinderFrame((width - windowWidth) / 2, top + raised + rim,
                    windowWidth, windowHeight, guiScale);
            var body = new CameraBounds(left, top + raised, bodyWidth, totalHeight - raised);
            int shutterWidth = Math.min(bodyWidth - rim * 2, Math.max(10, button));
            var shutter = new CameraBounds(body.right() - rim - shutterWidth, top, shutterWidth, raised);
            var strip = new CameraBounds(left, frame.bottom(), bodyWidth, stripHeight);

            var buttons = new ArrayList<CameraBounds>(BUTTONS);
            for (int i = 0; i < BUTTONS; i++) {
                int col = rows == 1 ? i : i % 4;
                int cols = rows == 1 ? BUTTONS : i < 4 ? 4 : 3;
                int right = body.right() - rim - (cols - 1 - col) * step;
                buttons.add(new CameraBounds(right - button, strip.y() + gap + (rows == 1 ? 0 : i / 4) * step,
                        button, button));
            }
            int readoutY = strip.y() + gap + (rows - 1) * step;
            int readoutWidth = (rows == 1 ? buttons.getFirst() : buttons.get(4)).x() - left - rim - gap;
            int readoutLimit = mode == StripMode.FULL || mode == StripMode.NO_FILM ? FULL_READOUT : ICON_READOUT;
            int reserved = Math.min(readoutWidth, readoutLimit);
            var readout = reserved < 5 ? null : new CameraBounds(left + rim, readoutY, reserved, button);
            var film = mode == StripMode.FULL ? new CameraBounds(left + rim + FULL_READOUT + gap, readoutY, FILM, button) : null;
            return new CompactCameraLayout(frame, body, shutter, strip, readout, film, null, List.copyOf(buttons), mode);
        }
        return null;
    }

    CompactCameraLayout shifted(int x) {
        return new CompactCameraLayout(frame.shifted(x), shift(body, x), shift(shutter, x), shift(strip, x),
                shift(readout, x), shift(film, x), shift(credit, x), buttons.stream().map(b -> shift(b, x)).toList(), mode);
    }

    private static CameraBounds shift(CameraBounds bounds, int x) {
        return bounds == null ? null : new CameraBounds(bounds.x() + x, bounds.y(), bounds.width(), bounds.height());
    }

    static StripMode reflow(int width, int button, int gap) {
        int free = width - BUTTONS * (button + gap);
        if (free >= FULL_READOUT + gap + FILM) return StripMode.FULL;
        if (free >= FULL_READOUT) return StripMode.NO_FILM;
        if (free >= ICON_READOUT) return StripMode.ICONS;
        return StripMode.TWO_ROWS;
    }

    private static int gap(int button) {
        return button >= 8 ? 2 : 1;
    }

    private static int rim(int button, int cameraScale) {
        return button >= 12 ? (cameraScale >= 4 ? 4 : 3) : gap(button);
    }

    enum StripMode { FULL, NO_FILM, ICONS, TWO_ROWS }
}
