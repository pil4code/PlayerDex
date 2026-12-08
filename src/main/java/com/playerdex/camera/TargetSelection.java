package com.playerdex.camera;

import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;
import com.playerdex.data.DexStore;

final class TargetSelection {
    private TargetSelection() {
    }

    static <T> List<Candidate<T>> ordered(List<Candidate<T>> candidates, ViewfinderFrame frame, double maxDistance) {
        return ordered(candidates, frame, maxDistance, 0);
    }

    static <T> List<Candidate<T>> ordered(List<Candidate<T>> candidates, ViewfinderFrame frame, double maxDistance,
                                         int minimumSubjectPercent) {
        var seen = new HashSet<UUID>();
        return candidates.stream()
                .filter(candidate -> candidate.visible && candidate.distanceSquared <= maxDistance * maxDistance)
                .filter(candidate -> frame.contains(candidate.x, candidate.y))
                .filter(candidate -> candidate.visibleHeight >= frame.height() * minimumSubjectPercent / 100.0)
                .sorted(Comparator.<Candidate<T>>comparingDouble(candidate -> frame.centerDistanceSquared(candidate.x, candidate.y))
                        .thenComparingDouble(Candidate::distanceSquared).thenComparing(Candidate::uuid))
                .filter(candidate -> seen.add(candidate.uuid))
                .toList();
    }

    static double visibleHeight(ViewfinderFrame frame, double headY, double feetY) {
        return Math.max(0, Math.min(frame.bottom(), Math.max(headY, feetY))
                - Math.max(frame.top(), Math.min(headY, feetY)));
    }

    static <T> List<T> credit(List<Candidate<T>> ordered, int maximum) {
        return markers(ordered, maximum).stream().map(Candidate::subject).toList();
    }

    static <T> List<Candidate<T>> markers(List<Candidate<T>> ordered, int maximum) {
        var marked = ordered.subList(0, Math.min(ordered.size(), maximum));
        for (int i = marked.size(); i < ordered.size(); i++) {
            var subject = ordered.get(i);
            if (DexStore.ME.equals(subject.uuid())) {
                var selfie = new java.util.ArrayList<>(marked);
                selfie.set(maximum - 1, subject);
                return List.copyOf(selfie);
            }
        }
        return marked;
    }

    record Candidate<T>(T subject, UUID uuid, boolean visible, double distanceSquared, double x, double y,
                        double visibleHeight, CameraBounds body, boolean worldNametag) {
        Candidate(T subject, UUID uuid, boolean visible, double distanceSquared, double x, double y,
                  double visibleHeight) {
            this(subject, uuid, visible, distanceSquared, x, y, visibleHeight, null, false);
        }

        Candidate(T subject, UUID uuid, boolean visible, double distanceSquared, double x, double y) {
            this(subject, uuid, visible, distanceSquared, x, y, Double.POSITIVE_INFINITY);
        }
    }
}
