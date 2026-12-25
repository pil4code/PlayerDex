package com.playerdex.data;

import com.playerdex.collection.EntryQuery;
import com.playerdex.collection.FilterSet;
import com.playerdex.collection.Rarity;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

/** Damaged and newer files, saving while the game reads, and editor history. */
public final class RecoveryTests {
    private static final UUID GOOD = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID BAD = UUID.fromString("22222222-2222-4222-8222-222222222222");

    public static void run(Path root) throws IOException {
        loading(root);
        entries(root);
        saving(root);
        editorHistory(root);
    }

    private static String entry(UUID id, int timesSeen) {
        return "\"%s\":{\"uuid\":\"%s\",\"username\":\"Bob\",\"firstSeen\":1,\"lastSeen\":2,\"timesSeen\":%d}".formatted(id, id, timesSeen);
    }

    private static Path file(Path root, String name, String json) throws IOException {
        var folder = Files.createDirectories(root.resolve(name));
        return Files.writeString(folder.resolve("dex.json"), json);
    }

    private static long backups(Path file) throws IOException {
        try (var files = Files.list(file.getParent())) {
            return files.filter(path -> path.getFileName().toString().startsWith("dex.broken-")).count();
        }
    }

    private static void loading(Path root) throws IOException {
        String options = "\"camera\":{\"maxPhotoDistance\":12,\"preferences\":{\"choices\":{\"NEW_A\":\"on\",\"NEW_B\":\"on\",\"GRID\":\"on\"}}}";
        var unknown = file(root, "unknown-options", "{\"formatVersion\":6," + options + ",\"entries\":{" + entry(GOOD, 1) + "}}");
        var dex = DexStore.load(unknown);
        check(dex.get(GOOD) != null && dex.cameraSettings().thirdsGrid() && dex.cameraSettings().maxPhotoDistance() == 12
                && dex.loadStatus() == DexStore.LoadStatus.OK && backups(unknown) == 0, "Unknown camera options are ignored");

        String newerText = "{\"formatVersion\":7," + options + ",\"future\":[1],\"entries\":{" + entry(GOOD, 1) + "," + entry(BAD, 0) + "}}";
        var newer = file(root, "newer", newerText);
        dex = DexStore.load(newer);
        dex.toggleNotifications();
        check(dex.get(GOOD) != null && dex.loadStatus() == DexStore.LoadStatus.NEWER && !dex.save()
                && Files.readString(newer).equals(newerText) && backups(newer) == 0, "A newer file is readable and never changed");
        var redesigned = file(root, "redesigned", "{\"formatVersion\":9,\"people\":[]}");
        check(DexStore.load(redesigned).loadStatus() == DexStore.LoadStatus.NEWER && backups(redesigned) == 0
                && Files.readString(redesigned).contains("people"), "An unreadable newer file is never replaced");

        String damagedText = "{\"formatVersion\":6,\"camera\":{\"maxZoom\":\"wide\"},\"entries\":{" + entry(GOOD, 5) + "," + entry(BAD, 0)
                + ",\"not-a-uuid\":null}}";
        var damaged = file(root, "damaged", damagedText);
        dex = DexStore.load(damaged);
        check(dex.get(GOOD).timesSeen() == 5 && dex.get(BAD) == null && dex.loadStatus() == DexStore.LoadStatus.REPAIRED
                && dex.cameraSettings().equals(CameraSettings.DEFAULT), "Only the damaged parts are dropped");
        check(backups(damaged) == 1 && Files.readString(damaged.resolveSibling(dex.backupName())).equals(damagedText),
                "The damaged original is preserved");
        check(DexStore.load(damaged).loadStatus() == DexStore.LoadStatus.OK && backups(damaged) == 1, "A repaired file loads cleanly");

        var broken = file(root, "broken", "{oops");
        dex = DexStore.load(broken);
        check(dex.loadStatus() == DexStore.LoadStatus.RESET && dex.entries().isEmpty() && backups(broken) == 1, "Unreadable JSON starts a new Book");
    }

    private static void entries(Path root) {
        String face = new String(Character.toChars(0x1F600));
        var bob = new DexEntry(GOOD, "Bob", 1, 2, 1, "unknown", List.of());
        check(bob.withNote("a".repeat(199) + face).note().equals("a".repeat(199)), "The note limit never splits an emoji");
        check(bob.withNote("a".repeat(198) + face).note().endsWith(face), "An emoji that fits is kept");

        var dex = DexStore.load(root.resolve("search/dex.json"));
        dex.put(bob.withNote("Sold me a Hyperion"));
        dex.put(new DexEntry(BAD, "Alice", 1, 2, 1, "unknown", List.of()));
        check(EntryQuery.find(dex, "hyper", new FilterSet(), EntryQuery.Sort.AZ).equals(List.of(dex.get(GOOD))), "Search finds note text");
        check(EntryQuery.find(dex, "ALI", new FilterSet(), EntryQuery.Sort.AZ).equals(List.of(dex.get(BAD))), "Search still finds names");

        check(CameraSettings.DEFAULT.preferences().quality() == PhotoQuality.MEDIUM, "New photos default to Medium");
        var limits = CameraSettings.DEFAULT.withLimits(48, 60, false);
        check(limits.maxPhotoDistance() == 48 && limits.maxPhotosPerPlayer() == 60 && !limits.savedMessage(), "Photo limits are adjustable");
    }

    private static void saving(Path root) throws IOException {
        var path = root.resolve("parallel/dex.json");
        var dex = DexStore.load(path);
        for (int i = 0; i < 400; i++) dex.put(new DexEntry(UUID.randomUUID(), "P" + i, 1, 2, 1, "unknown", List.of()));
        var bob = new DexEntry(GOOD, "Bob", 1, 2, 1, "unknown", List.of());
        dex.put(bob);
        var failures = new java.util.concurrent.atomic.AtomicInteger();
        var saver = new Thread(() -> { for (int i = 0; i < 40; i++) { dex.toggleNotifications(); if (!dex.save()) failures.incrementAndGet(); } });
        saver.start();
        // Photo commits save while they hold the store lock. This must not deadlock with a normal save.
        for (int i = 1; i <= 40; i++) {
            int count = i;
            dex.update(GOOD, entry -> entry.seenAs("Bob", 2, count));
            if (!dex.commitPhotos(List.of(dex.get(GOOD)), java.util.Map.of(), List.of())) failures.incrementAndGet();
        }
        try { saver.join(20_000); }
        catch (InterruptedException interrupted) { throw new AssertionError(interrupted); }
        check(!saver.isAlive() && failures.get() == 0, "Parallel saves finish");
        check(dex.save() && DexStore.load(path).get(GOOD).timesSeen() == 40, "An older snapshot never replaces a newer one");
    }

    private static void editorHistory(Path root) throws IOException {
        var dex = DexStore.load(file(root, "editor", "{\"formatVersion\":6,\"editorMode\":true,\"entries\":{" + entry(GOOD, 1) + "}}"));
        var list = dex.rarityList();
        Files.writeString(list.path(), "{\"players\":[{\"name\":\"Bob\",\"tier\":\"LEGENDARY\",\"tags\":[]}],\"tagDefinitions\":[]}");
        list.reload();
        check(dex.rarity(dex.get(GOOD)) == Rarity.LEGENDARY, "A name-only pin applies before it is locked");
        list.lockName(GOOD, "Bob");
        check(dex.rarity(dex.get(GOOD)) == Rarity.LEGENDARY && !list.undo(), "Automatic locking uses no undo step");
        list.set(GOOD, "Bob", Rarity.RARE);
        list.set(GOOD, "Bob", Rarity.EPIC);
        list.cache(new RarityList.Profile(BAD, "Alice", 5));
        list.set(GOOD, "Bob", Rarity.COMMON);
        check(list.undo() && dex.rarity(dex.get(GOOD)) == Rarity.EPIC, "First undo");
        check(list.undo() && dex.rarity(dex.get(GOOD)) == Rarity.RARE, "Second undo goes further back");
        check(list.undo() && dex.rarity(dex.get(GOOD)) == Rarity.LEGENDARY && !list.undo(), "Undo stops at the oldest change");
        check(list.cached("Alice") != null, "Undo keeps looked-up names");
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
