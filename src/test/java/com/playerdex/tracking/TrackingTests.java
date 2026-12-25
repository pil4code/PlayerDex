package com.playerdex.tracking;

import com.playerdex.camera.TargetSelectionTests;
import com.playerdex.collection.CollectionTests;
import com.playerdex.data.PhotoStoreTests;

import java.io.IOException;
import java.util.UUID;

public final class TrackingTests {
    public static void main(String[] args) throws IOException {
        realPlayerFilter();
        encounterCooldown();
        TargetSelectionTests.run();
        CollectionTests.run();
        com.playerdex.collection.AchievementTests.run();
        PhotoStoreTests.run();
        var recovery = java.nio.file.Files.createTempDirectory("playerdex-recovery-");
        com.playerdex.data.RecoveryTests.run(recovery);
        try (var files = java.nio.file.Files.walk(recovery)) {
            for (var path : files.sorted(java.util.Comparator.reverseOrder()).toList()) java.nio.file.Files.delete(path);
        }
        com.playerdex.data.FreshInstallTests.run();
        com.playerdex.screen.BookLayoutTests.run();
        com.playerdex.screen.UiIconTests.run();
        System.out.println("PlayerDex unit tests passed (tracking, camera, collection, achievements, and migration).");
    }

    private static void realPlayerFilter() {
        UUID local = UUID.fromString("dbf867cd-8350-423a-aab7-94d872cf704d");
        UUID remote = UUID.fromString("0b22c35e-1b9c-4ea1-b8da-dff780b33954");
        UUID npc = UUID.fromString("0b22c35e-1b9c-3ea1-b8da-dff780b33954");
        expect(PlayerFilter.isLikelyRealPlayer(remote, local), "Accept a remote v4 UUID");
        expect(!PlayerFilter.isLikelyRealPlayer(local, local), "Skip the local player");
        expect(!PlayerFilter.isLikelyRealPlayer(npc, local), "Skip a non-v4 NPC UUID");
        expect(!PlayerFilter.isLikelyRealPlayer(null, local), "Skip a missing UUID");
    }

    private static void encounterCooldown() {
        long lastSeen = 100_000;
        long cooldown = SightingCooldown.COOLDOWN_MILLIS;
        expect(!SightingCooldown.isNewEncounter(lastSeen, lastSeen, false), "Skip a same-tick sighting");
        expect(!SightingCooldown.isNewEncounter(lastSeen, lastSeen + cooldown - 1, false),
                "A short disappearance stays in the same encounter");
        expect(SightingCooldown.isNewEncounter(lastSeen, lastSeen + cooldown, false),
                "Count a return at the cooldown boundary");
        expect(!SightingCooldown.isNewEncounter(lastSeen, lastSeen + 2 * cooldown, true),
                "A continuously present player stays in the same encounter even after a long gap between scans");
        expect(!SightingCooldown.isNewEncounter(lastSeen, lastSeen - 1, false),
                "A clock adjustment cannot create another encounter");
    }

    private static void expect(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
