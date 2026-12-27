package com.playerdex.collection;

import com.playerdex.data.DexEntry;
import com.playerdex.data.DexStore;

import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.time.ZoneId;

public final class EntryQuery {
    private static final Comparator<DexEntry> NAME = Comparator
            .comparing(DexEntry::username, String.CASE_INSENSITIVE_ORDER).thenComparing(DexEntry::uuid);

    private EntryQuery() {}

    public static List<DexEntry> find(DexStore store, String search, FilterSet filter, Sort sort) {
        return find(store.entries(), search, filter, sort, store::rarityDetails, System.currentTimeMillis(), ZoneId.systemDefault());
    }

    public static List<DexEntry> find(Collection<DexEntry> entries, String search, FilterSet filter, Sort sort,
                                      Function<DexEntry, IdentityRarity.Result> rarity, long now, ZoneId zone) {
        String needle = search.strip().toLowerCase(Locale.ROOT);
        long today = FilterSet.recentCutoff("today", now, zone);
        long week = FilterSet.recentCutoff("week", now, zone);
        Comparator<DexEntry> order = sort == Sort.RAREST
                ? Comparator.<DexEntry, Rarity>comparing(entry -> rarity.apply(entry).tier()).reversed()
                    .thenComparingInt(IdentityRarity::length).thenComparingLong(DexEntry::timesSeen)
                : sort.order;
        return entries.stream().filter(entry -> needle.isEmpty() || entry.username().toLowerCase(Locale.ROOT).contains(needle)
                        || entry.note().toLowerCase(Locale.ROOT).contains(needle)
                        || entry.formerNames().stream().anyMatch(name -> name.toLowerCase(Locale.ROOT).contains(needle)))
                .filter(entry -> (!filter.active("favorite") || entry.favorite())
                        && (!filter.active("photo") || !entry.photos().isEmpty())
                        && (!filter.active("note") || !entry.note().isBlank())
                        && filter.matches("rarity", choice -> choice.equals(rarity.apply(entry).tier().name()))
                        && filter.matches("length", choice -> choice.equals(IdentityRarity.band(IdentityRarity.length(entry))))
                        && filter.matches("tags", choice -> rarity.apply(entry).tags().stream().anyMatch(tag -> tag.id().equals(choice)))
                        && filter.matches("recent", choice -> entry.lastSeen() >= (choice.equals("today") ? today : week)))
                .sorted(order.thenComparing(NAME)).toList();
    }

    public enum Sort {
        RECENT("playerdex.ui.recently_seen", Comparator.comparingLong(DexEntry::lastSeen).reversed()),
        FIRST("playerdex.ui.first_seen", Comparator.comparingLong(DexEntry::firstSeen)),
        MOST("playerdex.ui.most_seen_suffix", Comparator.comparingLong(DexEntry::timesSeen).reversed()),
        RAREST("playerdex.ui.rarest", null),
        AZ("playerdex.ui.name_a_z", NAME),
        SHORTEST("playerdex.sort.shortest", Comparator.comparingInt(IdentityRarity::length)),
        PHOTOS("playerdex.sort.photos", Comparator.<DexEntry>comparingInt(entry -> entry.photos().size()).reversed());

        private final String label;
        private final Comparator<DexEntry> order;

        Sort(String label, Comparator<DexEntry> order) {
            this.label = label;
            this.order = order;
        }

        public String label() { return com.playerdex.UiText.get(label); }
    }

}
