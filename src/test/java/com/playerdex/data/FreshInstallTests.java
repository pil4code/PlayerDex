package com.playerdex.data;

import com.playerdex.collection.Rarity;
import com.playerdex.data.CameraPreferences.Option;

import java.nio.file.Files;
import java.util.Map;

public final class FreshInstallTests {
    private FreshInstallTests() {}

    public static void run() throws java.io.IOException {
        var profile = Files.createTempDirectory("playerdex-fresh-install-");
        try {
            var path = profile.resolve("dex.json");
            check(Files.notExists(path), "Start without a Dex file");
            var dex = DexStore.load(path);
            var camera = dex.cameraSettings();
            var prefs = camera.preferences();
            check(dex.recentEntries().isEmpty(), "A fresh profile starts with an empty Dex");
            check(dex.notificationsEnabled() && !dex.editorMode(), "Notifications on and maintainer actions hidden");
            check(!dex.emptyPreview(profile.resolve("normal-empty.json")).editorMode(), "Normal empty previews keep the Editor hidden");
            var maintainer = profile.resolve("maintainer.json");
            Files.writeString(maintainer, "{\"formatVersion\":6,\"entries\":{},\"editorMode\":true}");
            var preview = DexStore.load(maintainer).emptyPreview(profile.resolve("maintainer-empty.json"));
            check(preview.editorMode() && preview.recentEntries().isEmpty(), "An empty maintainer preview keeps its Editor tab");
            check(!dex.skinFetchPreferences().automatic() && dex.skinFetchPreferences().needsConsent(), "Mojang fetching is opt-in");
            check(dex.collectionSettings().uiEffects() && dex.collectionSettings().achievementToasts()
                    && dex.collectionSettings().noteMaxLength() == 200, "Collection and effects defaults");
            check(camera.maxPhotoDistance() == 48 && camera.maxPhotosPerPlayer() == 20 && camera.maxZoom() == 4
                    && camera.maxSubjects() == 3, "Distance, gallery cap, zoom and subject defaults");
            check(camera.flash() && camera.shutterSound() && camera.freezeFrame() && camera.developPreview()
                    && camera.savedMessage() && camera.scaleSensitivity() && camera.playerDexZoom() == null, "Capture defaults");
            var choices = Map.ofEntries(
                    Map.entry(Option.SCOPE, "hypixel"), Map.entry(Option.NAMETAGS, "off"), Map.entry(Option.PAUSED, "off"),
                    Map.entry(Option.SHORTCUT, "auto"), Map.entry(Option.ASPECT, "wide"), Map.entry(Option.QUALITY, "medium"),
                    Map.entry(Option.STYLE, "camera_body"), Map.entry(Option.GRID, "off"), Map.entry(Option.STORAGE_CAP, "1024"),
                    Map.entry(Option.HIGH_CONTRAST, "off"), Map.entry(Option.DISPLAY_QUALITY, "original"),
                    Map.entry(Option.WELCOME_SEEN, "off"), Map.entry(Option.HOOKS, "on"), Map.entry(Option.SCALE, "auto"),
                    Map.entry(Option.COMPACT_SIZE, "medium"), Map.entry(Option.DIMMING, "0"), Map.entry(Option.MARKERS, "brackets"),
                    Map.entry(Option.MARKER_NAMES, "off"), Map.entry(Option.MAIN_ONLY, "off"),
                    Map.entry(Option.LOOK, "natural"), Map.entry(Option.TIMER, "off"));
            choices.forEach((key, value) -> check(prefs.get(key).equals(value), "Fresh default for " + key));
            check(prefs.minimumSubjectPercent() == 6, "Default subject height is six percent");
            check(dex.profile().frame().equals("leather") && dex.profile().background().equals("paper")
                    && dex.profile().motto().isEmpty() && dex.profile().featuredPhoto() == null, "Default Profile card");
            var rarity = dex.rarityList().rules();
            check(rarity == RarityList.DEFAULTS && Files.notExists(dex.rarityList().path()),
                    "Clean profiles use the shipped roster without a local list");
            check(rarity.nameLength().equals(Map.of(
                    "1-2", Rarity.EPIC, "3", Rarity.RARE, "4", Rarity.UNCOMMON, "5+", Rarity.COMMON)),
                    "Players without a pin use the shipped name-length tiers");
        } finally {
            try (var paths = Files.walk(profile)) {
                for (var path : paths.sorted(java.util.Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
            }
        }
    }

    private static void check(boolean condition, String description) {
        if (!condition) throw new AssertionError(description);
    }
}
