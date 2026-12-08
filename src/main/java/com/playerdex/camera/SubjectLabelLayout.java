package com.playerdex.camera;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntUnaryOperator;

final class SubjectLabelLayout {
    private SubjectLabelLayout() {
    }

    static List<Label> place(ViewfinderFrame frame, List<? extends TargetSelection.Candidate<?>> credited,
                             boolean otherNames, int textHeight, double minimumHeight, IntUnaryOperator widths) {
        var aperture = new CameraBounds(frame.left(), frame.top(), frame.width(), frame.height()).inset(2);
        var occupied = new ArrayList<CameraBounds>();
        for (int i = 0; i < credited.size(); i++) {
            var subject = credited.get(i);
            if (subject.body() != null) occupied.add(subject.body());
            int radius = markerRadius(i);
            occupied.add(new CameraBounds((int) subject.x() - radius, (int) subject.y() - radius,
                    2 * radius + 1, 2 * radius + 1));
        }
        var labels = new ArrayList<Label>();
        for (int i = 0; i < (otherNames ? credited.size() : Math.min(1, credited.size())); i++) {
            var subject = credited.get(i);
            if (subject.worldNametag() || subject.body() == null || subject.visibleHeight() < minimumHeight) continue;
            int width = widths.applyAsInt(i);
            if (width <= 0 || width > aperture.width() || textHeight > aperture.height()) continue;
            int anchor = Math.min(subject.body().y(), (int) subject.y() - markerRadius(i));
            var bounds = find(aperture, (int) subject.x(), anchor, width, textHeight, occupied);
            if (bounds != null) {
                labels.add(new Label(i, bounds));
                occupied.add(bounds.inset(-1));
            }
        }
        return labels;
    }

    static int markerRadius(int index) {
        return index == 0 ? 8 : 4;
    }

    private static CameraBounds find(CameraBounds aperture, int center, int anchor, int width, int height,
                                     List<CameraBounds> occupied) {
        int base = Math.clamp(anchor - height - 2, aperture.y(), aperture.bottom() - height);
        // Clamp the plate as a whole. If clamping would put it on the model,
        // only horizontal offsets and rows above the subject are candidates.
        for (int row = 0; row < 3; row++) {
            int y = base - row * (height + 2);
            if (y + height > anchor - 1 || y < aperture.y()) continue;
            int shift = Math.max(4, width / 2);
            for (int offset : new int[]{0, -shift, shift}) {
                int x = Math.clamp(center - width / 2 + offset, aperture.x(), aperture.right() - width);
                var area = new CameraBounds(x, y, width, height);
                if (occupied.stream().noneMatch(area::overlaps)) return area;
            }
        }
        return null;
    }

    record Label(int subjectIndex, CameraBounds bounds) { }
}
