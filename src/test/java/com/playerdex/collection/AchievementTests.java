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
        check(Achievement.DEFINITIONS.stream().filter(a -> a.category() == Achievement.Category.PHOTOGRAPHY).count() == 6,
                "Active photo achievements use Photography");
        check(Achievement.DEFINITIONS.stream().filter(a -> a.category() == Achievement.Category.COLLECTION).count() == 7,
                "Active encounter achievements use Collection");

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

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
