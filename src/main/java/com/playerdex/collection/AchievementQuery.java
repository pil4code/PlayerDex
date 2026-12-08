package com.playerdex.collection;

import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

public final class AchievementQuery {
    private static final long WEEK = Duration.ofDays(7).toMillis();
    private AchievementQuery() {}

    public static List<Patch> find(FilterSet filters, Function<String, Long> unlockedAt, boolean newest, long now) {
        Comparator<Patch> defaultOrder = Comparator.comparingInt(patch -> patch.achievement().order());
        Comparator<Patch> order = newest
                ? Comparator.comparing(Patch::earnedAt, Comparator.nullsLast(Comparator.reverseOrder())).thenComparing(defaultOrder)
                : defaultOrder;
        return Achievement.DEFINITIONS.stream().map(definition -> new Patch(definition, unlockedAt.apply(definition.id())))
                .filter(patch -> !filters.active("earned") || patch.earnedAt() != null)
                .filter(patch -> !filters.active("locked") || patch.earnedAt() == null)
                .filter(patch -> filters.matches("category", value -> value.equals(categoryKey(patch.achievement().category()))))
                .filter(patch -> !filters.active("earned_recent") || patch.earnedAt() != null && patch.earnedAt() >= now - WEEK)
                .sorted(order).toList();
    }

    public static String categoryKey(Achievement.Category category) { return category.name().toLowerCase(Locale.ROOT); }

    public record Patch(Achievement achievement, Long earnedAt) {}
}
