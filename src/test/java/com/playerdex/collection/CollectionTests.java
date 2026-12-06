package com.playerdex.collection;

import com.playerdex.data.DexEntry;
import com.playerdex.data.DexStore;
import com.playerdex.data.RarityList;
import com.playerdex.data.PhotoMetadata;
import com.playerdex.data.PhotoAspect;
import com.playerdex.data.PhotoStore.SavedPhoto;
import java.time.ZoneId;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class CollectionTests {
    private static final ZoneId UTC = ZoneId.of("UTC");
    private static final long NOW = Instant.parse("2026-12-05T12:00:00Z").toEpochMilli();

    public static void run() {
        var rules = RarityList.DEFAULTS;
        String[] names = {"A", "AB", "ABC", "ABCD", "ABCDE"};
        Rarity[] wanted = {Rarity.EPIC, Rarity.EPIC, Rarity.RARE, Rarity.UNCOMMON, Rarity.COMMON};
        for (int i = 0; i < names.length; i++) {
            var result = IdentityRarity.of(entry(i + 1, names[i], NOW, 80), rules);
            check(result.tier() == wanted[i] && result.tags().size() == (i == 4 ? 0 : 1), "Name tier and automatic tag");
        }
        var alpha = entry(1, "Alpha", NOW - 86400000L, 5).withFavorite(true).withNote("note");
        var beta = entry(2, "Beta", NOW, 10).withPhotos(List.of("100.png")).withCape("old");
        var gamma = entry(3, "Gamma", NOW - 1, 1).withFavorite(true);
        var three = entry(4, "Ada", NOW - 2, 2);
        var entries = List.of(alpha, beta, gamma, three);
        var filters = new FilterSet();
        check(find(entries, "", filters, EntryQuery.Sort.RAREST).equals(List.of(three, beta, gamma, alpha)),
                "Rarest sorts by tier, name length, encounters and name");
        check(find(entries, "", filters, EntryQuery.Sort.PHOTOS).getFirst().equals(beta), "Most photos");
        check(find(entries, "", filters, EntryQuery.Sort.SHORTEST).getFirst().equals(three), "Shortest name");
        filters.toggle("rarity", "RARE");
        filters.toggle("rarity", "UNCOMMON");
        filters.toggle("recent", "today");
        check(find(entries, "", filters, EntryQuery.Sort.MOST).equals(List.of(beta, three)), "OR inside rarity and AND with recent");
        filters.toggle("tags", "length:4");
        check(find(entries, "be", filters, EntryQuery.Sort.AZ).equals(List.of(beta)), "Tag and search combine");
        filters.toggle("length", "3");
        check(find(entries, "", filters, EntryQuery.Sort.AZ).isEmpty(), "Length combines with tag");
        filters.clear();
        filters.toggle("favorite", FilterSet.TOGGLE);
        filters.toggle("note", FilterSet.TOGGLE);
        check(find(entries, "", filters, EntryQuery.Sort.RECENT).equals(List.of(alpha)), "Favorite and note AND");
        filters.clear();
        filters.toggle("recent", "week");
        check(find(entries, "alpha", filters, EntryQuery.Sort.RECENT).equals(List.of(alpha)), "Recent window");
        check(beta.shiny() && Achievement.DEFINITIONS.stream().noneMatch(a -> a.id().startsWith("cape_") || a.id().equals("shiny_hunter")),
                "Existing shiny data does not expose an award");
        check(DexStats.from(entries).entries() == 4, "Stats still counts all entries");

        var one = new SavedPhoto(alpha.uuid(), "1.png", new PhotoMetadata(List.of(alpha.uuid()), alpha.uuid(),
                1, NOW - 86400000L, false, 1, PhotoAspect.WIDE));
        var two = new SavedPhoto(beta.uuid(), "2.png", new PhotoMetadata(List.of(beta.uuid(), DexStore.ME), beta.uuid(),
                2, NOW, false, 2, PhotoAspect.PORTRAIT));
        var all = List.of(one, two);
        var namesById = Map.of(alpha.uuid(), "Alpha", beta.uuid(), "Beta", DexStore.ME, "Me");
        filters.clear();
        check(GalleryQuery.find(all, namesById, "", filters, GalleryQuery.Sort.OLDEST, NOW, UTC).equals(all), "Oldest photos");
        filters.toggle("group", "on");
        filters.toggle("selfies", "on");
        filters.toggle("aspect", "PORTRAIT");
        filters.toggle("aspect", "WIDE");
        filters.toggle("zoomed", "on");
        filters.toggle("recent", "today");
        check(GalleryQuery.find(all, namesById, "mE", filters, GalleryQuery.Sort.HIGHEST_ZOOM, NOW, UTC).equals(List.of(two)),
                "Gallery matches any subject and combines ribbons");
    }

    private static List<DexEntry> find(List<DexEntry> entries, String search, FilterSet filters, EntryQuery.Sort sort) {
        return EntryQuery.find(entries, search, filters, sort, entry -> IdentityRarity.of(entry, RarityList.DEFAULTS), NOW, UTC);
    }

    private static DexEntry entry(int id, String name, long last, long count) {
        return new DexEntry(new UUID(id, id), name, 1, last, count, "unknown", List.of());
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
