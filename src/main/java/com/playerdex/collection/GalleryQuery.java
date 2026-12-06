package com.playerdex.collection;

import com.playerdex.data.DexEntry;
import com.playerdex.data.DexStore;
import com.playerdex.data.PhotoStore.SavedPhoto;

import java.time.ZoneId;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

public final class GalleryQuery {
    private GalleryQuery() {}

    public static List<SavedPhoto> find(List<SavedPhoto> photos, Map<UUID, String> names, String query,
                                        FilterSet filters, Sort sort, long now, ZoneId zone) {
        String text = query.strip().toLowerCase(Locale.ROOT);
        long today = FilterSet.recentCutoff("today", now, zone);
        long week = FilterSet.recentCutoff("week", now, zone);
        return photos.stream().filter(shot -> {
            var photo = shot.metadata();
            return (!filters.active("selfies") || photo.subjects().contains(DexStore.ME))
                    && (!filters.active("group") || photo.subjects().size() >= 2)
                    && (!filters.active("zoomed") || photo.zoom() > 1.5)
                    && filters.matches("aspect", value -> value.equals(photo.aspect().name()))
                    && filters.matches("recent", value -> photo.timestamp() >= (value.equals("today") ? today : week))
                    && (text.isEmpty() || photo.subjects().stream().map(id -> names.getOrDefault(id, ""))
                        .anyMatch(name -> name.toLowerCase(Locale.ROOT).contains(text)));
        }).sorted(sort.order.thenComparing(SavedPhoto::key)).toList();
    }

    public enum Sort {
        NEWEST(Comparator.<SavedPhoto>comparingLong(p -> p.metadata().timestamp()).reversed()),
        OLDEST(Comparator.comparingLong(p -> p.metadata().timestamp())),
        MOST_PLAYERS(Comparator.<SavedPhoto>comparingInt(p -> p.metadata().subjects().size()).reversed()),
        HIGHEST_ZOOM(Comparator.<SavedPhoto>comparingDouble(p -> p.metadata().zoom()).reversed());

        final Comparator<SavedPhoto> order;
        Sort(Comparator<SavedPhoto> order) { this.order = order; }
        public String label() { return com.playerdex.UiText.get("playerdex.gallery.sort." + name()); }
    }
}
