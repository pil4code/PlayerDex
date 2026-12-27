package com.playerdex.data;

import com.playerdex.data.CameraPreferences.Option;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

final class BackupTests {
    private static final UUID ALICE = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID BOB = UUID.fromString("22222222-2222-4222-8222-222222222222");

    private record Profile(DexStore dex, PhotoStore photos, AchievementLog log, DexBackup backup) {
        static Profile open(Path root) {
            var folder = root.resolve("config");
            var dex = DexStore.load(folder.resolve("dex.json"));
            var photos = new PhotoStore(folder.resolve("photos"), dex);
            var log = AchievementLog.load(folder.resolve("achievements.json"));
            return new Profile(dex, photos, log, new DexBackup(dex, photos, log, root));
        }

        void photo(UUID id, String name, long time) throws IOException {
            photos.add(List.of(new PhotoStore.Subject(id, name)), time, 1, false, 1, new BufferedImage(32, 24, BufferedImage.TYPE_INT_RGB));
        }

        Path file(UUID id, int index) { return photos.path(id, dex.get(id).photos().get(index)); }
    }

    static void run(Path root) throws IOException {
        var old = Profile.open(root.resolve("old"));
        old.photo(ALICE, "Alice", 100);
        old.dex.update(ALICE, entry -> entry.withNote("met at hub").withFavorite(true).seenAs("Alicia", 200, 7));
        old.dex.updateCameraPreferences(old.dex.cameraSettings().preferences().with(Option.LOOK, "warm"));
        old.log.unlock("photographer", 150);
        var skin = old.dex.folder().resolve("skins").resolve(ALICE + ".png");
        Files.createDirectories(skin.getParent());
        javax.imageio.ImageIO.write(new BufferedImage(64, 64, BufferedImage.TYPE_INT_ARGB), "PNG", skin.toFile());
        Path file = old.backup.save();
        check(!old.backup.save().equals(file) && old.backup.list().size() == 2, "Two backups in one second do not replace each other");
        var found = old.backup.list().getFirst();
        check(found.info().players() == 1 && found.info().photos() == 1, "The list says what a backup holds");

        // A different computer that already has a Dex of its own.
        var fresh = Profile.open(root.resolve("fresh"));
        fresh.photo(BOB, "Bob", 300);
        fresh.log.unlock("first_entry", 50);
        Path bobsPhoto = fresh.file(BOB, 0);
        fresh.dex.setSkinFetchPreferences(fresh.dex.skinFetchPreferences().withAutomatic(false, false));
        long revision = fresh.dex.collectionRevision();
        var result = fresh.backup.restore(file);
        check(result.players() == 1 && result.photos() == 1 && fresh.dex.collectionRevision() > revision, "A restore reports what it loaded");
        for (var profile : List.of(fresh, Profile.open(root.resolve("fresh")))) {
            var alice = profile.dex.get(ALICE);
            check(alice != null && profile.dex.get(BOB) == null && alice.username().equals("Alicia") && alice.note().equals("met at hub")
                    && alice.favorite() && alice.timesSeen() == 7 && alice.formerNames().equals(List.of("Alice")), "The restored entry is complete");
            check(Files.isRegularFile(profile.file(ALICE, 0)) && profile.photos.metadata(ALICE, alice.photos().getFirst()) != null, "Photos come back");
            check(profile.log.unlockedAt("photographer") == 150L && profile.log.unlockedAt("first_entry") == null, "Achievements come back");
            check(profile.dex.cameraSettings().preferences().look() == PhotoLook.WARM, "Settings come back");
        }
        check(Files.isRegularFile(fresh.dex.folder().resolve("skins").resolve(ALICE + ".png")), "Skins come back");
        check(Files.notExists(bobsPhoto), "Photos of the replaced Dex do not linger");
        check(clean(fresh), "No unpacked files are left behind");

        // The automatic backup undoes the restore.
        fresh.backup.restore(result.previous());
        check(fresh.dex.get(BOB) != null && fresh.dex.get(ALICE) == null && Files.isRegularFile(bobsPhoto)
                && fresh.log.unlockedAt("first_entry") == 50L, "The previous Dex can be restored");

        // None of these may change anything.
        var before = Files.readString(fresh.dex.folder().resolve("dex.json"));
        refuse(fresh, zip(root.resolve("empty.zip"), Map.of("other.txt", "hi")), false);
        refuse(fresh, zip(root.resolve("nodex.zip"), Map.of("playerdex-backup.json", "{\"version\":1,\"created\":1}")), false);
        refuse(fresh, zip(root.resolve("broken.zip"), Map.of("playerdex-backup.json", "{\"version\":1,\"created\":1}", "dex.json", "{oops")), false);
        refuse(fresh, zip(root.resolve("badlog.zip"), Map.of("playerdex-backup.json", "{\"version\":1,\"created\":1}",
                "dex.json", "{\"formatVersion\":6,\"entries\":{}}", "achievements.json", "[]")), false);
        refuse(fresh, zip(root.resolve("newer.zip"), Map.of("playerdex-backup.json", "{\"version\":1,\"created\":1}",
                "dex.json", "{\"formatVersion\":99,\"entries\":{}}")), true);
        refuse(fresh, zip(root.resolve("future.zip"), Map.of("playerdex-backup.json", "{\"version\":2,\"created\":1}")), true);
        Files.writeString(root.resolve("text.zip"), "not a zip");
        refuse(fresh, root.resolve("text.zip"), false);
        check(Files.readString(fresh.dex.folder().resolve("dex.json")).equals(before) && fresh.dex.get(BOB) != null, "A refused file changes nothing");
        Files.copy(root.resolve("text.zip"), fresh.backup.folder().resolve("text.zip"));
        check(fresh.backup.list().stream().filter(item -> item.info() == null).count() == 1, "Unreadable files are listed as such");

        // Names in the zip that the Dex does not ask for are ignored, and a damaged photo is skipped.
        var sneaky = root.resolve("sneaky.zip");
        try (var source = new ZipFile(file.toFile()); var out = new ZipOutputStream(Files.newOutputStream(sneaky))) {
            for (var entry : source.stream().toList()) {
                out.putNextEntry(new ZipEntry(entry.getName()));
                if (entry.getName().startsWith("photos/")) out.write("not a picture".getBytes());
                else source.getInputStream(entry).transferTo(out);
                out.closeEntry();
            }
            out.putNextEntry(new ZipEntry("../../escaped.txt"));
            out.write(1);
            out.closeEntry();
        }
        check(fresh.backup.restore(sneaky).photos() == 0 && fresh.dex.get(ALICE) != null, "A damaged photo does not stop a restore");
        try (var paths = Files.walk(root)) {
            check(paths.noneMatch(path -> path.getFileName().toString().equals("escaped.txt")), "A zip cannot write outside the Dex");
        }

        var newer = root.resolve("newer/config/dex.json");
        Files.createDirectories(newer.getParent());
        Files.writeString(newer, "{\"formatVersion\":99,\"entries\":{}}");
        var readOnly = Profile.open(root.resolve("newer"));
        Path copy = readOnly.backup.save();
        try (var zip = new ZipFile(copy.toFile())) { check(zip.getEntry("dex.json") != null, "A newer Dex can still be copied"); }
        refuse(readOnly, file, true);
        check(Files.readString(newer).contains("99"), "A newer Dex is never replaced");
    }

    private static void refuse(Profile profile, Path file, boolean newer) {
        try { profile.backup.restore(file); }
        catch (IOException expected) {
            check(expected instanceof DexBackup.NewerVersionException == newer, "Reason for " + file.getFileName() + ": " + expected);
            check(clean(profile), "No unpacked files after " + file.getFileName());
            return;
        }
        throw new AssertionError("Restored " + file.getFileName());
    }

    private static boolean clean(Profile profile) {
        try (var files = Files.list(profile.dex.folder())) {
            return files.noneMatch(path -> path.getFileName().toString().startsWith("restore-"));
        } catch (IOException failure) { throw new AssertionError(failure); }
    }

    private static Path zip(Path path, Map<String, String> files) throws IOException {
        try (var out = new ZipOutputStream(Files.newOutputStream(path))) {
            for (var file : files.entrySet()) {
                out.putNextEntry(new ZipEntry(file.getKey()));
                out.write(file.getValue().getBytes());
                out.closeEntry();
            }
        }
        return path;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
