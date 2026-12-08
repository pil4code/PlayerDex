package com.playerdex.collection;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Set;
import java.util.function.Predicate;

/** Empty groups match everything. Choices within one group are alternatives. */
public final class FilterSet {
    public static final String TOGGLE = "on";
    private final HashMap<String, Set<String>> groups = new HashMap<>();

    public Set<String> values(String group) { return groups.getOrDefault(group, Set.of()); }
    public boolean active(String group) { return groups.containsKey(group); }
    public int count() { return groups.size(); }
    public void clear() { groups.clear(); }

    public void toggle(String group, String value) {
        var choices = groups.computeIfAbsent(group, ignored -> new HashSet<>());
        if (!choices.add(value)) choices.remove(value);
        if (choices.isEmpty()) groups.remove(group);
    }

    public boolean matches(String group, Predicate<String> condition) {
        var choices = groups.get(group);
        if (choices == null) return true;
        for (String choice : choices) if (condition.test(choice)) return true;
        return false;
    }

    public static boolean recent(String choice, long timestamp, long now, ZoneId zone) {
        return timestamp >= recentCutoff(choice, now, zone);
    }

    public static long recentCutoff(String choice, long now, ZoneId zone) {
        LocalDate today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        return (choice.equals("today") ? today : today.minusDays(6)).atStartOfDay(zone).toInstant().toEpochMilli();
    }
}
