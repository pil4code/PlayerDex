package com.playerdex.camera;

import java.util.List;
import java.util.UUID;
import com.playerdex.data.PhotoAspect;
import com.playerdex.data.PhotoQuality;
import com.playerdex.data.DexStore;

public final class TargetSelectionTests {
    private TargetSelectionTests() {
    }

    public static void run() {
        frameCoordinates();
        expect(CameraControlLayout.MAIN.equals(List.of(CameraAction.ASPECT, CameraAction.GRID, CameraAction.FLASH,
                CameraAction.QUALITY, CameraAction.ZOOM_OUT, CameraAction.ZOOM_IN, CameraAction.MENU)),
                "Quick strip exposes essential controls only");
        selectionAndCredit();
        CameraLayoutTests.run();
        SubjectLabelTests.run();
        zoom();
        quality();
    }

    private static void frameCoordinates() {
        for (int[] size : List.of(new int[]{854, 480, 2}, new int[]{1921, 1081, 3},
                new int[]{3440, 1440, 1}, new int[]{600, 900, 5})) {
            ViewfinderFrame frame = ViewfinderFrame.fit(size[0], size[1], size[2]);
            expect(frame != null && frame.left() >= 0 && frame.top() >= 0
                    && frame.right() * frame.guiScale() <= size[0] && frame.bottom() * frame.guiScale() <= size[1],
                    "GUI coordinates map to an in-bounds framebuffer crop");
            expect(Math.abs(frame.width() - frame.height() * 232.0 / 246) <= 0.5,
                    "The guide matches the aperture aspect ratio within GUI pixel rounding");
            expect(Math.abs((frame.left() + frame.right()) * frame.guiScale() - size[0]) < size[2] * 2,
                    "Odd framebuffer widths keep the guide centered");
        }
        expect(ViewfinderFrame.fit(0, 0, 1) == null, "Skip a minimized framebuffer");
        var wide = ViewfinderFrame.fit(1101, 701, 2, 1.5);
        var scene = PhotoFrame.layout(wide.width(), wide.height()).scene();
        expect(Math.abs(scene.width() / (double) scene.height() - 1.5) < 0.02,
                "A wider window keeps its composition inside the polaroid");
        expect(!wide.insideAperture(wide.left(), wide.top())
                && wide.insideAperture(wide.left() + 10, wide.top() + 10), "Round aperture corners are excluded");
        var settings = com.playerdex.data.CameraSettings.DEFAULT;
        for (int[] size : List.of(new int[]{854, 480, 2}, new int[]{1101, 701, 2}, new int[]{3440, 1440, 3},
                new int[]{768, 1024, 2})) {
            var lcd = ViewfinderFrame.fit(size[0], size[1], size[2], settings.apertureAspect(), settings.hasCameraBody());
            var layout = new HandheldCameraLayout(lcd);
            expect(layout.x(68) == lcd.left() && layout.x(708) == lcd.right()
                    && layout.y(128) == lcd.top() && layout.y(488) == lcd.bottom(),
                    "The camera shell aligns with the photo aperture");
            expect(layout.x(0) >= 0 && layout.y(0) >= 0 && layout.x(880) * size[2] <= size[0]
                    && layout.y(555) * size[2] <= size[1], "The camera shell stays inside the viewport");
            var crop = PhotoFrame.layout(lcd.width(), lcd.height()).scene();
            expect(Math.abs(crop.width() / (double) crop.height() - 16.0 / 9) < 0.02,
                    "An automatically sized LCD preserves its widescreen framing on the polaroid");
            for (var aspect : PhotoAspect.values()) {
                for (int uiScale = 0; uiScale <= 5; uiScale++) {
                    var aperture = ViewfinderFrame.fit(size[0], size[1], size[2], aspect.ratio(), true, uiScale);
                    var pixels = aperture.framebufferRect();
                    var paper = PhotoFrame.layout(pixels.width, pixels.height);
                    expect(paper.scene().width() == pixels.width && paper.scene().height() == pixels.height
                            && paper.width() == pixels.width + 2 * paper.scene().x()
                            && paper.height() - pixels.height - paper.scene().y() > paper.scene().y(),
                            "Paper follows every scene ratio with a thicker caption edge");
                    
                    expect(Math.abs(aperture.width() - aperture.height() * aspect.ratio()) <= 2.5
                            && pixels.x + pixels.width <= size[0] && pixels.y + pixels.height <= size[1],
                            "Every ratio and camera scale maps to the framebuffer bounds");
                    expect(uiScale == 0 || (pixels.width % uiScale == 0 && pixels.height % uiScale == 0),
                            "Explicit camera scale aligns the crop dimensions to physical pixels");
                }
            }
        }
    }

    private static void selectionAndCredit() {
        var frame = new ViewfinderFrame(30, 20, 100, 100, 2);
        var candidates = List.of(
                new TargetSelection.Candidate<>("third", new UUID(0, 3), true, 4, 110, 70),
                new TargetSelection.Candidate<>("second", new UUID(0, 2), true, 1, 95, 70),
                new TargetSelection.Candidate<>("center", new UUID(0, 1), true, 20, 80, 70),
                new TargetSelection.Candidate<>("wall", new UUID(0, 4), false, 1, 80, 70),
                new TargetSelection.Candidate<>("outside", new UUID(0, 5), true, 1, 130, 70),
                new TargetSelection.Candidate<>("distant", new UUID(0, 6), true, 577, 80, 70));
        var ordered = TargetSelection.ordered(candidates, frame, 24);
        expect(TargetSelection.credit(ordered, 3).equals(List.of("center", "second", "third")),
                "Credit all eligible subjects with the most central first");
        expect(TargetSelection.credit(ordered, 2).equals(List.of("center", "second")),
                "The photo credit cap removes subjects furthest from center");
        expect(TargetSelection.markers(ordered, 2).stream().map(TargetSelection.Candidate::subject).toList()
                .equals(TargetSelection.credit(ordered, 2)), "Markers and photo credits use the same capped list");
        expect(TargetSelection.credit(List.of(), 3).isEmpty(), "An empty frame has no credits");
        var tiny = new TargetSelection.Candidate<>("Tiny", new UUID(0, 7), true, 2, 80, 70, 5.9);
        var selfie = new TargetSelection.Candidate<>("Me", DexStore.ME, true, 3, 114, 70, 6);
        var filtered = TargetSelection.ordered(List.of(candidates.get(2), tiny, selfie), frame, 24, 6);
        expect(TargetSelection.credit(filtered, 2).equals(List.of("center", "Me"))
                && TargetSelection.credit(filtered, 1).equals(List.of("Me")),
                "Visible, sufficiently large selfies keep Me as a credited subject within the cap");
        expect(TargetSelection.visibleHeight(frame, 10, 25) == 5, "Count only projected height inside the window");
    }

    private static void quality() {
        for (PhotoQuality quality : PhotoQuality.values()) {
            var small = quality.sceneSize(120, 90);
            expect(small.width == 120 && small.height == 90, "Photo presets never upscale small sources");
            var large = quality.sceneSize(9000, 12000);
            expect(large.height == quality.longEdge() && large.width == Math.round(large.height * 0.75),
                    "Large portrait crops retain their aspect and respect the quality cap");
        }
    }

    private static void zoom() {
        var zoom = new CameraZoom();
        zoom.reset(0);
        zoom.adjust(1, 0, 4);
        double intermediate = zoom.sample(40_000_000);
        expect(intermediate > 1 && intermediate < 1.25, "Zoom interpolates instead of snapping");
        zoom.adjust(40, 40_000_000, 4);
        expect(zoom.sample(1_500_000_000) == 4, "Ease to a configured maximum");
        zoom.adjust(-40, 1_500_000_000, 4);
        expect(zoom.sample(3_000_000_000L) == 1, "Clamp to the standard FOV");
        expect(new com.playerdex.data.CameraSettings(null, null, null, null, 12.0, null, null, null, null,
                null, null, null, null, null)
                .maxZoom() == 8, "The maximum zoom setting has an 8x hard cap");
        expect(Math.abs(CameraZoom.fovAtZoom(90, 2) - 53.130102) < 0.000001, "Zoom is a tangent ratio");
        expect(Math.abs(CameraZoom.fovAtZoom(94, 1) - 94) < 0.000001, "1x keeps the current dynamic FOV");
        expect(Math.abs(CameraZoom.effectiveZoom(82, CameraZoom.fovAtZoom(82, 4)) - 4) < 0.000001,
                "Extracted field of view can recover effective zoom");
        expect(CameraZoom.effectiveZoom(70, 110) == 1, "A wider FOV does not count as zoom");
        expect(CameraZoom.fovAtZoom(75, 0) == 75, "Invalid sub-1x magnification is clamped");
    }

    private static void expect(boolean valid, String message) {
        if (!valid) {
            throw new AssertionError(message);
        }
    }
}
