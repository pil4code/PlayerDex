package com.playerdex.camera;

import com.playerdex.data.CameraPreferences;
import com.playerdex.data.CameraPreferences.Option;
import java.util.List;
import java.util.UUID;

final class SubjectLabelTests {
    private SubjectLabelTests() {
    }

    static void run() {
        var frame = new ViewfinderFrame(10, 10, 100, 100, 2);
        var main = subject("Main", 1, 59, 63, 30, false);
        var near = subject("Near", 2, 62, 63, 30, false);
        var edge = subject("Edge", 3, 106, 83, 30, false);
        var repeat = subject("Main", 1, 95, 76, 30, false);
        var worldTag = subject("HasVanillaLabel", 4, 32, 76, 30, true);
        var small = subject("Tiny", 5, 32, 87, 5, false);
        var top = subject("TopEdge", 6, 24, 20, 30, false);
        var ordered = TargetSelection.ordered(List.of(main, near, edge, repeat, worldTag, small, top), frame, 24);
        var credited = TargetSelection.markers(ordered, 10);
        var defaults = new CameraPreferences(null, null);
        var primary = SubjectLabelLayout.place(frame, credited, defaults.enabled(Option.MARKER_NAMES), 9, 12, i -> 26);
        expect(defaults.get(Option.MARKERS).equals("ticks") && names(primary, credited).equals(List.of("Main")),
                "The default shows the main label only and uses secondary ticks");
        var extended = SubjectLabelLayout.place(frame, credited, true, 9, 12, i -> 26);
        expect(names(extended, credited).equals(List.of("Main", "Near", "Edge")),
                "Additional labels avoid the top edge, tiny subjects, and existing vanilla names");
        expect(TargetSelection.credit(ordered, 10).stream().filter("Main"::equals).count() == 1,
                "Duplicate render states do not duplicate markers or credits");
        var edgeArea = extended.getLast().bounds();
        expect(edgeArea.right() == frame.right() - 2, "The complete plate is clamped at the side edge");
        expect(extended.get(1).bounds().y() < extended.getFirst().bounds().y(), "Crowded labels stack upwards");
        for (int i = 0; i < extended.size(); i++) {
            var area = extended.get(i).bounds();
            var subject = credited.get(extended.get(i).subjectIndex());
            expect(area.bottom() < subject.body().y() && area.y() >= frame.top(),
                    "The plate is fully above its subject and inside the aperture");
            expect(credited.stream().noneMatch(candidate -> area.overlaps(candidate.body())),
                    "The plate avoids each credited subject's body");
            for (int j = i + 1; j < extended.size(); j++) {
                expect(!area.inset(-1).overlaps(extended.get(j).bounds()), "Labels keep a visible gap");
            }
        }
        var capped = TargetSelection.markers(ordered, 1);
        var labels = SubjectLabelLayout.place(frame, capped, true, 9, 12, i -> 26);
        expect(names(labels, capped).equals(TargetSelection.credit(ordered, 1)), "Capped-out players get neither label nor credit");
        expect(SubjectLabelLayout.place(frame, List.of(worldTag), true, 9, 12, i -> 26).isEmpty(),
                "A vanilla main nametag suppresses only the PlayerDex overlay");
    }

    private static TargetSelection.Candidate<String> subject(String name, int id, int x, int y, int height, boolean worldTag) {
        return new TargetSelection.Candidate<>(name, new UUID(0, id), true, 1, x, y, height,
                new CameraBounds(x - 5, y - height / 2, 10, height), worldTag);
    }

    private static List<String> names(List<SubjectLabelLayout.Label> labels, List<TargetSelection.Candidate<String>> credited) {
        return labels.stream().map(label -> credited.get(label.subjectIndex()).subject()).toList();
    }

    private static void expect(boolean valid, String message) {
        if (!valid) throw new AssertionError(message);
    }
}
