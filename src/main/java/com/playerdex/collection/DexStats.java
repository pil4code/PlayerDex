package com.playerdex.collection;

import com.playerdex.data.DexEntry;
import com.playerdex.data.DexStore;
import com.playerdex.data.PhotoMetadata;

import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;

public record DexStats(int entries, long sightings, long photos, int favorites, int notes,
                       Map<Rarity, Integer> byRarity, DexEntry mostSeen, DexEntry newest, long startedAt,
                       long groupPhotos, long maxZoomPhotos, long selfies, long photobombs) {
    public static DexStats from(DexStore store) {
        var me = store.get(DexStore.ME);
        return from(store.entries(), store.photoMetadata(), me == null ? java.util.List.of() : me.photos(), store::rarity);
    }

    public static DexStats from(Collection<DexEntry> entries) {
        return from(entries, Map.of(), java.util.List.of(), entry -> IdentityRarity.of(entry, com.playerdex.data.RarityList.DEFAULTS).tier());
    }

    private static DexStats from(Collection<DexEntry> entries, Map<String, PhotoMetadata> metadata,
                                 Collection<String> selfiePhotos, java.util.function.Function<DexEntry, Rarity> rarity) {
        var counts = new EnumMap<Rarity, Integer>(Rarity.class);
        long sightings = 0;
        long photos = 0;
        var shared = new HashSet<String>();
        int favorites = 0;
        int notes = 0;
        long start = Long.MAX_VALUE;
        DexEntry mostSeen = null;
        DexEntry newest = null;
        var nameOrder = Comparator.comparing(DexEntry::username, String.CASE_INSENSITIVE_ORDER)
                .thenComparing(DexEntry::uuid);
        var sightingOrder = Comparator.comparingLong(DexEntry::timesSeen).reversed().thenComparing(nameOrder);
        var newestOrder = Comparator.comparingLong(DexEntry::firstSeen).reversed().thenComparing(nameOrder);
        for (DexEntry entry : entries) {
            sightings += Math.min(entry.timesSeen(), Long.MAX_VALUE - sightings);
            for (String photo : entry.photos()) {
                if (photo.startsWith("shared-")) {
                    shared.add(photo);
                } else {
                    photos++;
                }
            }
            favorites += entry.favorite() ? 1 : 0;
            notes += entry.note().isBlank() ? 0 : 1;
            counts.merge(rarity.apply(entry), 1, Integer::sum);
            if (mostSeen == null || sightingOrder.compare(entry, mostSeen) < 0) {
                mostSeen = entry;
            }
            if (newest == null || newestOrder.compare(entry, newest) < 0) {
                newest = entry;
            }
            start = Math.min(start, entry.firstSeen());
        }
        shared.addAll(selfiePhotos);
        long groups = 0, maximumZoom = 0, photobombs = 0;
        for (String photo : shared) {
            PhotoMetadata info = metadata.get(photo);
            if (info != null) {
                groups += info.visibleSubjects() >= 3 ? 1 : 0;
                maximumZoom += info.maxZoom() ? 1 : 0;
                photobombs += info.subjects().contains(DexStore.ME) && info.visibleSubjects() > 1 ? 1 : 0;
            }
        }
        return new DexStats(entries.size(), sightings, photos + shared.size(), favorites, notes, Map.copyOf(counts),
                mostSeen, newest, entries.isEmpty() ? -1 : start, groups, maximumZoom, selfiePhotos.size(), photobombs);
    }
}
