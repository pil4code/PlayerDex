package com.playerdex.camera;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

record CameraControlLayout(CameraBounds screen, CameraBounds body, CameraBounds aperture, Map<CameraAction, CameraBounds> controls,
                           CameraBounds zoom, CameraBounds count, CameraBounds film, CameraBounds credit,
                           boolean iconReadout) {
    static final List<CameraAction> MAIN = List.of(CameraAction.ASPECT, CameraAction.GRID, CameraAction.FLASH,
            CameraAction.QUALITY, CameraAction.ZOOM_OUT, CameraAction.ZOOM_IN, CameraAction.MENU);

    static CameraControlLayout fit(ViewfinderFrame frame, CompactCameraLayout compact, int width, int height,
                                   boolean full, int uiScale, boolean free) {
        var screen = new CameraBounds(0, 0, width, height);
        var buttons = new EnumMap<CameraAction, CameraBounds>(CameraAction.class);
        var aperture = new CameraBounds(frame.left(), frame.top(), frame.width(), frame.height());
        if (compact != null) {
            for (int i = 0; i < MAIN.size(); i++) {
                buttons.put(MAIN.get(i), compact.buttons().get(i));
            }
            buttons.put(CameraAction.SHUTTER, compact.shutter());
            var readout = compact.readout();
            boolean icons = compact.mode() == CompactCameraLayout.StripMode.ICONS
                    || compact.mode() == CompactCameraLayout.StripMode.TWO_ROWS;
            var zoom = readout == null ? null : new CameraBounds(readout.x(), readout.y(), readout.width() / 2, readout.height());
            var count = readout == null ? null : new CameraBounds(zoom.right(), readout.y(),
                    readout.width() - zoom.width(), readout.height());
            return new CameraControlLayout(screen, compact.body(), aperture, buttons, zoom, count, compact.film(), compact.credit(), icons);
        }
        if (full) {
            var camera = new HandheldCameraLayout(frame);
            int size = Math.clamp(camera.pixels(26) + Math.max(0, uiScale - 2), 11, 23);
            artButton(buttons, camera, CameraAction.ASPECT, size, 103, 96, 142, 118);
            artButton(buttons, camera, CameraAction.GRID, size, 151, 96, 196, 118);
            artButton(buttons, camera, CameraAction.FLASH, size, 217, 96, 256, 118);
            artButton(buttons, camera, CameraAction.SHUTTER, size, 796, 78, 840, 104);
            artButton(buttons, camera, CameraAction.MENU, Math.max(size, camera.pixels(36)), 751, 304, 811, 364);
            artButton(buttons, camera, CameraAction.QUALITY, size, 729, 379, 780, 433);
            artButton(buttons, camera, CameraAction.ZOOM_IN, size, 783, 387, 830, 437);
            artButton(buttons, camera, CameraAction.ZOOM_OUT, size, 756, 442, 808, 488);
            var status = art(camera, 733, 138, 842, 230);
            var film = art(camera, 554, 499, 708, 525);
            var credit = art(camera, 68, 499, 546, 525);
            return new CameraControlLayout(screen, art(camera, 0, 0, 880, 555), aperture, buttons,
                    new CameraBounds(status.x(), status.y(), status.width(), status.height() / 2),
                    new CameraBounds(status.x(), status.midY(), status.width(), status.bottom() - status.midY()),
                    film, credit, false);
        }

        int widthLimit = frame.width();
        int statusX = frame.left();
        int statusY = frame.bottom() + 3;
        boolean status = statusY + 13 <= height && widthLimit >= 14;
        int side = Math.max(5, widthLimit / 4);
        CameraBounds zoom = status ? new CameraBounds(statusX, statusY, side, 13) : null;
        CameraBounds count = status ? new CameraBounds(frame.right() - side, statusY, side, 13) : null;
        CameraBounds credit = status ? new CameraBounds(zoom.right(), statusY, count.x() - zoom.right(), 13) : null;
        if (free) {
            int below = status ? credit.bottom() + 2 : frame.bottom() + 2;
            int available = Math.max(height - below, frame.top() - 2);
            int size = Math.min(16 + Math.max(0, uiScale - 2), Math.min((width - 4) / MAIN.size() - 1, available));
            if (size >= 3) {
                int x = (width - (size + 1) * MAIN.size() + 1) / 2;
                int y = below + size <= height ? below : frame.top() - size - 2;
                for (var action : MAIN) {
                    buttons.put(action, new CameraBounds(x, y, size, size));
                    x += size + 1;
                }
            }
        }
        return new CameraControlLayout(screen, screen, aperture, buttons, zoom, count, null, credit, false);
    }

    List<CameraBounds> occupied() {
        var bounds = new ArrayList<>(controls.values());
        for (var area : new CameraBounds[]{zoom, count, film, credit}) {
            if (area != null && area.width() > 0 && area.height() > 0) bounds.add(area);
        }
        return bounds;
    }

    static CameraBounds tooltip(CameraBounds screen, CameraBounds hovered, int width, int height,
                                List<CameraBounds> occupied) {
        CameraBounds inset = screen.inset(2);
        if (width > inset.width() || height > inset.height()) return null;
        int x = Math.clamp(hovered.midX() - width / 2, inset.x(), inset.right() - width);
        int y = Math.clamp(hovered.midY() - height / 2, inset.y(), inset.bottom() - height);
        // Check open space from each occupied edge. Clamping a mouse-relative
        // tooltip alone can put it back on top of the buttons near a screen edge.
        CameraBounds best = null;
        int distance = Integer.MAX_VALUE;
        for (var edge : occupied) {
            var choices = List.of(new CameraBounds(x, edge.y() - height - 3, width, height),
                    new CameraBounds(x, edge.bottom() + 3, width, height),
                    new CameraBounds(edge.x() - width - 3, y, width, height),
                    new CameraBounds(edge.right() + 3, y, width, height));
            for (var choice : choices) {
                if (inset.contains(choice) && occupied.stream().noneMatch(choice::overlaps)) {
                    int offset = Math.abs(choice.midX() - hovered.midX()) + Math.abs(choice.midY() - hovered.midY());
                    if (offset < distance) {
                        best = choice;
                        distance = offset;
                    }
                }
            }
        }
        return best;
    }

    private static void artButton(Map<CameraAction, CameraBounds> controls, HandheldCameraLayout camera,
                                  CameraAction action, int maxSize, int x, int y, int r, int b) {
        var area = art(camera, x, y, r, b);
        int size = Math.min(maxSize, Math.min(area.width(), area.height()));
        if (size >= 3) {
            controls.put(action, new CameraBounds(area.midX() - size / 2, area.midY() - size / 2, size, size));
        }
    }

    private static CameraBounds art(HandheldCameraLayout camera, int x, int y, int r, int b) {
        return new CameraBounds(camera.x(x), camera.y(y), camera.x(r) - camera.x(x), camera.y(b) - camera.y(y));
    }
    static final class Cache {
        private ViewfinderFrame frame;
        private CompactCameraLayout compact;
        private int width, height, scale;
        private boolean body, free;
        private CameraControlLayout layout;

        CameraControlLayout get(ViewfinderFrame nextFrame, CompactCameraLayout nextCompact, int w, int h,
                                boolean drawBody, int requestedScale, boolean cursorFree) {
            if (layout == null || w != width || h != height || requestedScale != scale || drawBody != body
                    || cursorFree != free || !nextFrame.equals(frame) || !java.util.Objects.equals(nextCompact, compact)) {
                layout = fit(nextFrame, nextCompact, w, h, drawBody, requestedScale, cursorFree);
                frame = nextFrame;
                compact = nextCompact;
                width = w;
                height = h;
                scale = requestedScale;
                body = drawBody;
                free = cursorFree;
            }
            return layout;
        }
    }
}
