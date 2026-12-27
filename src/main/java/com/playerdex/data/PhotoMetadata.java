package com.playerdex.data;

import java.util.List;
import java.util.UUID;

public record PhotoMetadata(List<UUID> subjects, UUID mainSubject, double zoom, long timestamp, boolean maxZoom,
                            int visibleSubjects, PhotoAspect aspect, PhotoPaper.Region region, PhotoQuality quality, PhotoLook look) {
    public PhotoMetadata(List<UUID> subjects, UUID mainSubject, double zoom, long timestamp, boolean maxZoom,
                         int visibleSubjects, PhotoAspect aspect, PhotoPaper.Region region, PhotoQuality quality) {
        this(subjects, mainSubject, zoom, timestamp, maxZoom, visibleSubjects, aspect, region, quality, null);
    }

    public PhotoMetadata(List<UUID> subjects, UUID mainSubject, double zoom, long timestamp, boolean maxZoom,
                         int visibleSubjects) {
        this(subjects, mainSubject, zoom, timestamp, maxZoom, visibleSubjects, null, null, null);
    }

    public PhotoMetadata(List<UUID> subjects, UUID mainSubject, double zoom, long timestamp, boolean maxZoom,
                         int visibleSubjects, PhotoAspect aspect) {
        this(subjects, mainSubject, zoom, timestamp, maxZoom, visibleSubjects, aspect, null, null);
    }

    public PhotoMetadata {
        subjects = subjects == null ? List.of() : List.copyOf(subjects);
        if (subjects.isEmpty() || !subjects.contains(mainSubject) || !Double.isFinite(zoom) || zoom < 1
                || timestamp < 0) {
            throw new IllegalArgumentException("Invalid PlayerDex photo metadata");
        }
        visibleSubjects = Math.max(visibleSubjects, subjects.size());
        aspect = aspect == null ? PhotoAspect.ORIGINAL : aspect;
        look = look == null ? PhotoLook.NATURAL : look;
    }
}
