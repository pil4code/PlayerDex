package com.playerdex.camera;

import com.playerdex.data.CameraPreferences.CompactSize;
import com.playerdex.data.PhotoAspect;
import java.util.List;

final class CameraLayoutTests {
    private CameraLayoutTests() {
    }

    static void run() {
        var normal = CompactCameraLayout.fit(1440, 900, 2, 16.0 / 9, 0, com.playerdex.data.CameraPreferences.CompactSize.MEDIUM);
        int iconPixels = Math.round(18 * CameraUi.compactIconScale(normal.buttons().getFirst().width() - 2, 2));
        if (iconPixels < 18 || iconPixels % 9 != 0) throw new AssertionError("Compact icons use whole physical-pixel steps");
        reflow();
        cachedControls();
        expect(CameraFeedback.previewWidth(76, 80, 4f / 3f) == 76, "A wide developing print uses the available width");
        expect(CameraFeedback.previewWidth(76, 80, 3f / 4f) == 60, "A portrait developing print respects the height constraint");
        expect(CompactCameraLayout.fit(0, 0, 0, 1.5, 1, CompactSize.MEDIUM) == null,
                "Ignore the aperture while the framebuffer is minimized");
        for (int[] pixels : List.of(new int[]{3440, 1440}, new int[]{1921, 1081}, new int[]{854, 480},
                new int[]{768, 1024}, new int[]{379, 209}, new int[]{196, 120}, new int[]{80, 64})) {
            for (int gui = 1; gui <= 6; gui++) {
                int width = pixels[0] / gui;
                int height = pixels[1] / gui;
                for (var aspect : PhotoAspect.values()) {
                    for (int scale = 0; scale <= 5; scale++) {
                        var frame = ViewfinderFrame.fit(pixels[0], pixels[1], gui, aspect.ratio(), true, scale);
                        if (frame != null) {
                            check(CameraControlLayout.fit(frame, null, width, height, true, scale, true), false);
                        }
                        var minimal = ViewfinderFrame.fit(pixels[0], pixels[1], gui, aspect.ratio(), false, scale);
                        if (minimal != null) {
                            var layout = CameraControlLayout.fit(minimal, null, width, height, false, scale, true);
                            check(layout, false);
                            if (layout.zoom() != null) expect(layout.zoom().x() == minimal.left() && layout.count().right() == minimal.right(),
                                    "Minimal status starts and ends at the window edges");
                        }
                        for (var size : CompactSize.values()) {
                            var compact = CompactCameraLayout.fit(pixels[0], pixels[1], gui, aspect.ratio(), scale, size);
                            if (compact == null) {
                                expect(width < 60 || height < 55,
                                        "Only tiny layouts may omit Compact: " + width + "×" + height + " " + size + " " + aspect + " UI " + scale);
                                continue;
                            }
                            checkCompact(compact, width, height, aspect, size);
                            check(CameraControlLayout.fit(compact.frame(), compact, width, height, false, scale, true), true);
                        }
                    }
                }
            }
        }
        expect(CompactCameraLayout.fit(1920, 1080, 2, 1.5, 1, CompactSize.SMALL).frame().height() == 216,
                "Small aperture targets 40 percent");
        expect(CompactCameraLayout.fit(1920, 1080, 2, 1.5, 1, CompactSize.MEDIUM).frame().height() == 270,
                "Medium aperture targets 50 percent");
        expect(CompactCameraLayout.fit(1920, 1080, 2, 1.5, 1, CompactSize.LARGE).frame().height() == 351,
                "Large aperture targets 65 percent");
    }

    private static void cachedControls() {
        var frame = ViewfinderFrame.fit(1440, 900, 2, 16.0 / 9, true, 0);
        var cache = new CameraControlLayout.Cache();
        var first = cache.get(frame, null, 720, 450, true, 0, false);
        expect(cache.get(frame, null, 720, 450, true, 0, false) == first, "Steady frames reuse control geometry");
        expect(cache.get(frame, null, 720, 450, true, 0, true) == cache.get(frame, null, 720, 450, true, 0, true),
                "Stable free-cursor frames also reuse geometry");
        expect(cache.get(frame, null, 640, 450, true, 0, false).screen().width() == 640,
                "Changing the viewport invalidates control geometry");
        if (!Boolean.getBoolean("playerdex.measureLayout")) return;
        for (int i = 0; i < 3000; i++) {
            benchValue = CameraControlLayout.fit(frame, null, 720, 450, true, 0, true);
            benchValue = cache.get(frame, null, 720, 450, true, 0, true);
        }
        long start = System.nanoTime();
        for (int i = 0; i < 20_000; i++) benchValue = CameraControlLayout.fit(frame, null, 720, 450, true, 0, true);
        double cold = (System.nanoTime() - start) / 20_000_000.0;
        start = System.nanoTime();
        for (int i = 0; i < 20_000; i++) benchValue = cache.get(frame, null, 720, 450, true, 0, true);
        System.out.printf(java.util.Locale.ROOT, "Camera layout fit %.4f us, cached %.4f us%n", cold,
                (System.nanoTime() - start) / 20_000_000.0);
    }

    private static volatile Object benchValue;

    private static void checkCompact(CompactCameraLayout compact, int width, int height, PhotoAspect aspect, CompactSize size) {
        var frame = compact.frame();
        var crop = frame.framebufferRect();
        expect(Math.abs(frame.width() - aspect.ratio() * frame.height()) <= 0.5, "Aperture keeps its photo aspect");
        expect(crop.x == frame.left() * frame.guiScale() && crop.y == frame.top() * frame.guiScale()
                && crop.getMaxX() == frame.right() * frame.guiScale() && crop.getMaxY() == frame.bottom() * frame.guiScale(),
                "Displayed aperture edges map exactly to the framebuffer crop");
        expect(Math.abs(2 * frame.left() + frame.width() - width) <= 1, "Aperture stays centered");
        expect(compact.strip().y() == frame.bottom() && frame.height() <= height * size.windowPercent() / 100.0,
                "Strip starts at the aperture edge and size never exceeds the preference");
        expect(compact.body().width() <= width * 0.60 && compact.body().bottom() - compact.shutter().y()
                <= height * size.bodyPercent() / 100.0, "Compact including its shutter respects its size cap");
        expect(compact.shutter().bottom() == compact.body().y() && compact.shutter().width() >= 10 && compact.shutter().height() >= 6,
                "Shutter remains visible above the bezel");
        expect(compact.body().bottom() + ViewfinderOverlay.slide(compact, height, 0) <= height,
                "Compact starts its animation inside the screen");
        expect(compact.buttons().stream().map(CameraBounds::width).distinct().count() == 1,
                "Compact controls are equal squares");
        expect(compact.buttons().stream().allMatch(compact.strip()::contains), "Compact controls stay in the strip");
    }

    private static void reflow() {
        expect(CompactCameraLayout.reflow(182, 12, 2) == CompactCameraLayout.StripMode.FULL, "Film fits");
        expect(CompactCameraLayout.reflow(181, 12, 2) == CompactCameraLayout.StripMode.NO_FILM, "Drop film first");
        expect(CompactCameraLayout.reflow(152, 12, 2) == CompactCameraLayout.StripMode.ICONS, "Then shorten the readout");
        expect(CompactCameraLayout.reflow(120, 12, 2) == CompactCameraLayout.StripMode.TWO_ROWS, "Split controls last");
    }

    private static void check(CameraControlLayout layout, boolean raisedShutter) {
        var occupied = layout.occupied();
        var shutter = raisedShutter ? layout.controls().get(CameraAction.SHUTTER) : null;
        for (int i = 0; i < occupied.size(); i++) {
            var bounds = occupied.get(i);
            expect(!layout.aperture().overlaps(bounds) && layout.screen().contains(bounds) && (bounds.equals(shutter) || layout.body().contains(bounds)),
                    "Control or readout outside screen or body: " + bounds + " in " + layout);
            for (int j = i + 1; j < occupied.size(); j++) {
                expect(!bounds.overlaps(occupied.get(j)), "Control or readout overlaps its neighbor: " + layout);
            }
        }
        for (var area : layout.controls().values()) {
            var tooltip = CameraControlLayout.tooltip(layout.screen(), area, 48, 15, occupied);
            expect(tooltip == null || layout.screen().contains(tooltip) && occupied.stream().noneMatch(tooltip::overlaps),
                    "Tooltip is clamped clear of the controls and readouts");
        }
    }

    private static void expect(boolean valid, String message) {
        if (!valid) throw new AssertionError(message);
    }
}
