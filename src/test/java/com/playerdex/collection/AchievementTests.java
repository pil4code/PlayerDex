package com.playerdex.collection;

import com.google.gson.JsonParser;
import com.playerdex.data.AchievementLog;

import java.nio.file.Files;
import java.time.Duration;
import java.util.Map;

public final class AchievementTests {
    public static void run() throws java.io.IOException {
        long now = 2_000_000_000_000L;
        var unlocked = Map.of("first_entry", now - Duration.ofDays(8).toMillis(), "photographer", now, "regular", now - 10);
        var filters = new FilterSet();
        check(AchievementQuery.find(filters, unlocked::get, false, now).getFirst().achievement().id().equals("first_entry"),
                "Default order follows the definitions");
        check(AchievementQuery.find(filters, unlocked::get, true, now).getFirst().achievement().id().equals("photographer"),
                "Newest attainment is shown first");
        filters.toggle("earned", FilterSet.TOGGLE);
        filters.toggle("earned_recent", FilterSet.TOGGLE);
        filters.toggle("category", "collection");
        check(AchievementQuery.find(filters, unlocked::get, true, now).stream().map(p -> p.achievement().id()).toList()
                .equals(java.util.List.of("regular")), "Recent, category and earned criteria combine");
        filters.toggle("category", "photography");
        check(AchievementQuery.find(filters, unlocked::get, true, now).size() == 2, "Category choices are alternatives");
        filters.toggle("locked", FilterSet.TOGGLE);
        check(AchievementQuery.find(filters, unlocked::get, true, now).isEmpty(), "Separate ribbons combine with AND");
        check(Achievement.DEFINITIONS.stream().filter(a -> a.category() == Achievement.Category.PHOTOGRAPHY).count() == 12,
                "Active photo achievements use Photography");
        check(Achievement.DEFINITIONS.stream().filter(a -> a.category() == Achievement.Category.COLLECTION).count() == 16,
                "Active encounter achievements use Collection");

        for (var achievement : Achievement.DEFINITIONS) {
            check(AchievementTests.class.getResource("/assets/playerdex/textures/gui/playerdex/patch_icon_" + achievement.icon() + ".png") != null,
                    "Patch art for " + achievement.id());
            check(Achievement.DEFINITIONS.get(achievement.order()) == achievement, "Order of " + achievement.id());
        }
        secrets();

        var folder = Files.createTempDirectory("playerdex-achievements-");
        var path = folder.resolve("achievements.json");
        try {
            Files.writeString(path, "{\"unlocks\":{\"shiny_hunter\":10,\"cape_first\":11,\"first_entry\":12}}");
            var log = AchievementLog.load(path);
            check(log.unlockedAt("shiny_hunter") == 10L && log.unlockedAt("first_entry") == 12L && !log.isFresh("first_entry"),
                    "Legacy retired IDs and unlock dates are preserved");
            check(log.unlock("note_taker", now) && log.isFresh("note_taker"), "Newly earned patches sparkle");
            log.save();
            var loaded = AchievementLog.load(path);
            check(loaded.isFresh("note_taker") && loaded.unlockedAt("cape_first") == 11L, "Freshness and old IDs round-trip");
            loaded.markSeen("note_taker");
            check(!loaded.isFresh("note_taker") && loaded.unlockedAt("note_taker") == now, "Hover clears only freshness");
        } finally { Files.deleteIfExists(path); Files.deleteIfExists(folder); }

        try (var lang = AchievementTests.class.getResourceAsStream("/assets/playerdex/lang/en_us.json")) {
            var strings = JsonParser.parseReader(new java.io.InputStreamReader(lang, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            check(strings.entrySet().stream().noneMatch(entry -> entry.getValue().getAsString()
                    .matches("(?is).*\\bawards\\b.*")), "No user-facing award labels remain");
            check(strings.entrySet().stream().noneMatch(entry -> entry.getValue().getAsString()
                    .toLowerCase(java.util.Locale.ROOT).contains("editor mode")), "Maintainer flag has no user-facing label");
        }
    }

    private static void secrets() throws java.io.IOException {
        check(DexStats.mirrored("Hannah") && DexStats.mirrored("x_x") && !DexStats.mirrored("oo") && !DexStats.mirrored("Alex"), "Mirrored names");
        var folder = Files.createTempDirectory("playerdex-secrets-");
        try {
            var dex = com.playerdex.data.DexStore.load(folder.resolve("dex.json"));
            var photos = new com.playerdex.data.PhotoStore(folder.resolve("photos"), dex);
            var id = java.util.UUID.randomUUID();
            var image = new java.awt.image.BufferedImage(32, 24, java.awt.image.BufferedImage.TYPE_INT_RGB);
            long night = java.time.LocalDateTime.of(2026, 5, 4, 1, 30).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli();
            for (var look : com.playerdex.data.PhotoLook.values()) photos.add(java.util.List.of(new com.playerdex.data.PhotoStore.Subject(id, "Hannah")),
                    night, 1, false, 5, com.playerdex.data.PhotoAspect.WIDE, image, null, null, look);
            dex.update(id, entry -> entry.seenAs("Bob", night, 2));
            var stats = DexStats.from(dex);
            check(stats.looks() == 3 && stats.nightPhotos() == 4 && stats.widestGroup() == 5 && stats.mostPhotosOfOne() == 4
                    && stats.renamed() == 1 && stats.mirroredNames() == 1 && stats.shortNames() == 1, "New achievement counts: " + stats);
            var profile = ProfileStats.compute(dex, photos.all(), AchievementLog.load(folder.resolve("achievements.json")), night);
            check(profile.closest().stream().noneMatch(item -> item.achievement().secret()), "The Profile never names a secret achievement");
            check(DexStats.from(com.playerdex.data.DexStore.load(folder.resolve("dex.json"))).looks() == 3, "The film look survives a restart");
        } finally {
            try (var paths = Files.walk(folder)) {
                for (var path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.delete(path);
            }
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
