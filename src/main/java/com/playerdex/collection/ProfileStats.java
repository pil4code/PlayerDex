package com.playerdex.collection;

import com.playerdex.data.AchievementLog;
import com.playerdex.data.DexEntry;
import com.playerdex.data.DexStore;
import com.playerdex.data.PhotoStore;

import java.time.Duration;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.UUID;
import java.util.WeakHashMap;
import java.util.concurrent.CompletableFuture;

public record ProfileStats(DexStats totals, List<DexEntry> mostSeen, List<DexEntry> newest,
                           List<Progress> closest, long photosThisWeek, DexEntry mostPhotographed, List<PhotoStore.SavedPhoto> photos) {
    private static final long WEEK = Duration.ofDays(7).toMillis();
    private static final WeakHashMap<DexStore, Cache> CACHES = new WeakHashMap<>();

    public static ProfileStats available(DexStore dex, PhotoStore photos, AchievementLog log) {
        Cache cache;
        synchronized (CACHES) { cache = CACHES.computeIfAbsent(dex, ignored -> new Cache()); }
        return cache.get(dex, photos, log);
    }

    public static ProfileStats compute(DexStore dex, List<PhotoStore.SavedPhoto> photos, AchievementLog log, long now) {
        var totals = DexStats.from(dex);
        var all = dex.entries();
        var names = Comparator.comparing(DexEntry::username, String.CASE_INSENSITIVE_ORDER).thenComparing(DexEntry::uuid);
        var hot = all.stream().sorted(Comparator.comparingLong(DexEntry::timesSeen).reversed().thenComparing(names)).limit(5).toList();
        var newest = all.stream().sorted(Comparator.comparingLong(DexEntry::firstSeen).reversed().thenComparing(names)).limit(5).toList();
        var closest = Achievement.DEFINITIONS.stream().filter(a -> !a.secret() && log.unlockedAt(a.id()) == null)
                .map(a -> new Progress(a, a.progress(totals)))
                .sorted(Comparator.comparingDouble(Progress::fraction).reversed().thenComparingInt(p -> p.achievement().order()))
                .limit(3).toList();
        var photoCounts = new HashMap<UUID, Integer>();
        long recent = 0;
        for (var photo : photos) {
            if (photo.metadata().timestamp() >= now - WEEK && photo.metadata().timestamp() <= now) recent++;
            photo.metadata().subjects().stream().distinct().filter(id -> !DexStore.ME.equals(id))
                    .forEach(id -> photoCounts.merge(id, 1, Integer::sum));
        }
        var top = all.stream().filter(p -> photoCounts.containsKey(p.uuid()))
                .min(Comparator.comparingInt((DexEntry p) -> photoCounts.get(p.uuid())).reversed().thenComparing(names)).orElse(null);
        return new ProfileStats(totals, hot, newest, closest, recent, top, photos);
    }

    public record Progress(Achievement achievement, long count) {
        public double fraction() { return count / (double) achievement.goal(); }
    }

    private record Revision(long entries, long achievements, long day) {}

    private static final class Cache {
        private Revision stored;
        private ProfileStats current;
        private boolean loading;
        private long retryAt;

        synchronized ProfileStats get(DexStore dex, PhotoStore photos, AchievementLog log) {
            long now = System.currentTimeMillis();
            var revision = new Revision(dex.collectionRevision(), log.revision(),
                    java.time.LocalDate.now().toEpochDay());
            if (!revision.equals(stored) && !loading && now >= retryAt) {
                loading = true;
                CompletableFuture.supplyAsync(() -> compute(dex, photos.all(), log, now))
                        .whenComplete((stats, failure) -> ready(revision, stats));
            }
            return current;
        }

        private synchronized void ready(Revision revision, ProfileStats stats) {
            loading = false;
            if (stats == null) {
                retryAt = System.currentTimeMillis() + 5000;
                return;
            }
            stored = revision;
            current = stats;
        }
    }
}
