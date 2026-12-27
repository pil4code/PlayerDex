package com.playerdex.data;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Saves the whole Dex to one zip file and loads it again.
 * Run {@link #save} and {@link #restore} on {@link LocalFiles}, where every other change to these files happens.
 */
public final class DexBackup {
    public static final Path DIRECTORY = Path.of("playerdex-backups");
    private static final int VERSION = 1;
    private static final String AUTOMATIC = "PlayerDex-before-restore-";
    private static final String INFO = "playerdex-backup.json", DEX = "dex.json", AWARDS = "achievements.json";
    private static final long MAX_JSON = 64L * 1024 * 1024, MAX_PHOTO = 32L * 1024 * 1024, MAX_SKIN = 64 * 1024;
    private static final DateTimeFormatter NAME = DateTimeFormatter.ofPattern("uuuu-MM-dd_HH-mm-ss");

    private final DexStore dex;
    private final PhotoStore photos;
    private final AchievementLog achievements;
    private final Path folder;

    public DexBackup(DexStore dex, PhotoStore photos, AchievementLog achievements, Path gameDirectory) {
        this.dex = dex;
        this.photos = photos;
        this.achievements = achievements;
        folder = gameDirectory.resolve(DIRECTORY);
    }

    public Path folder() { return folder; }

    public Path save() throws IOException { return save("PlayerDex-backup-", System.currentTimeMillis()); }

    private Path save(String prefix, long now) throws IOException {
        // A Dex from a newer version cannot be saved, but its untouched file can still be copied.
        if (dex.loadStatus() != DexStore.LoadStatus.NEWER && !dex.save()) throw new IOException("Could not write the current Dex");
        achievements.save();
        Files.createDirectories(folder);
        var files = new LinkedHashMap<String, Path>();
        files.put(DEX, dex.folder().resolve("dex.json"));
        files.put(AWARDS, dex.folder().resolve("achievements.json"));
        for (var entry : dex.galleries()) for (String photo : entry.photos()) {
            var file = photos.path(entry.uuid(), photo);
            files.put("photos/" + file.getParent().getFileName() + "/" + photo, file);
        }
        for (var entry : dex.galleries()) files.put("skins/" + entry.uuid() + ".png", dex.folder().resolve("skins").resolve(entry.uuid() + ".png"));
        long pictures = files.entrySet().stream().filter(file -> file.getKey().startsWith("photos/") && regular(file.getValue())).count();

        Path staged = Files.createTempFile(folder, "backup-", ".tmp");
        try {
            try (var zip = new ZipOutputStream(Files.newOutputStream(staged))) {
                zip.putNextEntry(new ZipEntry(INFO));
                zip.write(LocalJson.bytes(new Info(VERSION, now, dex.entries().size(), (int) pictures)));
                zip.closeEntry();
                for (var file : files.entrySet()) {
                    if (!regular(file.getValue())) continue;
                    // PNG files are compressed already.
                    zip.setLevel(file.getKey().endsWith(".png") ? Deflater.NO_COMPRESSION : Deflater.DEFAULT_COMPRESSION);
                    zip.putNextEntry(new ZipEntry(file.getKey()));
                    Files.copy(file.getValue(), zip);
                    zip.closeEntry();
                }
            }
            String stem = prefix + NAME.withZone(ZoneId.systemDefault()).format(Instant.ofEpochMilli(now));
            for (int copy = 1; ; copy++) {
                try { return Files.move(staged, folder.resolve(stem + (copy == 1 ? "" : "-" + copy) + ".zip")); }
                catch (FileAlreadyExistsException occupied) { /* Never replace an earlier backup. */ }
            }
        } finally { Files.deleteIfExists(staged); }
    }

    /** Every zip in the backup folder, newest first. Files that are not backups have no info. */
    public List<Found> list() throws IOException {
        if (!Files.isDirectory(folder)) return List.of();
        var found = new ArrayList<Found>();
        try (var paths = Files.list(folder)) {
            for (var path : paths.filter(path -> path.getFileName().toString().toLowerCase(java.util.Locale.ROOT).endsWith(".zip")).toList()) {
                Info info = null;
                try (var zip = new ZipFile(path.toFile())) { info = info(zip); }
                catch (IOException | RuntimeException unreadable) { /* Listed as unreadable. */ }
                found.add(new Found(path, info, info == null ? Files.getLastModifiedTime(path).toMillis() : info.created()));
            }
        }
        found.sort(Comparator.comparingLong(Found::created).reversed());
        return List.copyOf(found);
    }

    /**
     * Replaces the Dex with a backup. Everything is unpacked and checked first, and the current Dex is backed up,
     * so a bad file or a full disk leaves the current Dex as it was.
     */
    public Restored restore(Path file) throws IOException {
        if (dex.loadStatus() == DexStore.LoadStatus.NEWER) throw new NewerVersionException();
        Path staging = Files.createTempDirectory(Files.createDirectories(dex.folder()), "restore-");
        try (var zip = new ZipFile(file.toFile())) {
            if (info(zip).version() > VERSION) throw new NewerVersionException();
            if (!extract(zip, DEX, staging, MAX_JSON)) throw new IOException("The backup has no dex.json");
            var saved = DexStore.readBackup(staging.resolve(DEX));
            var awards = extract(zip, AWARDS, staging, MAX_JSON) ? AchievementLog.readBackup(staging.resolve(AWARDS)) : null;

            var pictures = new LinkedHashMap<String, Path>();
            for (var entry : saved.galleries()) for (String photo : entry.photos()) {
                var target = photos.path(entry.uuid(), photo);
                pictures.put("photos/" + target.getParent().getFileName() + "/" + photo, target);
            }
            unpackImages(zip, pictures, staging, MAX_PHOTO);
            var skins = new LinkedHashMap<String, Path>();
            for (var entry : saved.galleries()) skins.put("skins/" + entry.uuid() + ".png",
                    dex.folder().resolve("skins").resolve(entry.uuid() + ".png"));
            unpackImages(zip, skins, staging, MAX_SKIN);

            Path previous = dex.galleries().isEmpty() ? null : save(AUTOMATIC, System.currentTimeMillis());
            var obsolete = new HashSet<Path>();
            synchronized (dex) {
                for (var entry : dex.galleries()) for (String photo : entry.photos()) obsolete.add(photos.path(entry.uuid(), photo));
                // Photo names are unique, so these files only become visible once the new Dex links them.
                move(staging, pictures);
                move(staging, skins);
                if (!dex.replaceWith(saved)) throw new IOException("Could not write the restored Dex");
                if (awards != null) achievements.replaceWith(awards);
                for (var entry : dex.galleries()) for (String photo : entry.photos()) obsolete.remove(photos.path(entry.uuid(), photo));
            }
            achievements.save();
            // The automatic backup above holds these.
            for (var photo : obsolete) Files.deleteIfExists(photo);
            return new Restored(saved.entries().size(), pictures.size(), previous);
        } finally { deleteTree(staging); }
    }

    private static void move(Path staging, LinkedHashMap<String, Path> files) throws IOException {
        for (var file : files.entrySet()) {
            Files.createDirectories(file.getValue().getParent());
            Files.move(staging.resolve(file.getKey()), file.getValue(), StandardCopyOption.REPLACE_EXISTING);
        }
    }

    private static Info info(ZipFile zip) throws IOException {
        var entry = zip.getEntry(INFO);
        if (entry == null) throw new IOException("Not a PlayerDex backup");
        try (var input = zip.getInputStream(entry)) {
            var info = LocalJson.read(input.readNBytes(4096), Info.class);
            if (info == null || info.version() < 1 || info.created() < 0) throw new IOException("Not a PlayerDex backup");
            return info;
        }
    }

    private static void unpackImages(ZipFile zip, LinkedHashMap<String, Path> files, Path staging, long limit) throws IOException {
        for (var name : List.copyOf(files.keySet())) if (!unpackImage(zip, name, staging, limit)) files.remove(name);
    }

    /** A damaged picture is left out. It must not stop the rest from being restored. */
    private static boolean unpackImage(ZipFile zip, String name, Path staging, long limit) throws IOException {
        if (!extract(zip, name, staging, limit)) return false;
        try (var valid = PhotoPng.open(staging.resolve(name))) { return true; }
        catch (IOException damaged) { return false; }
    }

    /** Only names built from the checked Dex are ever looked up, so a zip cannot choose where files go. */
    private static boolean extract(ZipFile zip, String name, Path staging, long limit) throws IOException {
        var entry = zip.getEntry(name);
        if (entry == null) return false;
        Path target = staging.resolve(name);
        Files.createDirectories(target.getParent());
        try (InputStream input = zip.getInputStream(entry); var output = Files.newOutputStream(target)) {
            var buffer = new byte[16384];
            long total = 0;
            for (int read; (read = input.read(buffer)) >= 0; output.write(buffer, 0, read)) {
                if ((total += read) > limit) return false;
            }
        } catch (java.util.zip.ZipException damaged) { return false; }
        return true;
    }

    private static boolean regular(Path path) { return Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS); }

    private static void deleteTree(Path root) throws IOException {
        try (var paths = Files.walk(root)) {
            for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
        } catch (NoSuchFileException gone) { /* Nothing left to remove. */ }
    }

    public record Info(int version, long created, int players, int photos) {}
    public record Found(Path file, Info info, long created) {
        /** Made by the mod just before a restore. */
        public boolean automatic() { return file.getFileName().toString().startsWith(AUTOMATIC); }
    }
    public record Restored(int players, int photos, Path previous) {}

    public static final class NewerVersionException extends IOException {
        NewerVersionException() { super("This was saved by a newer version of PlayerDex"); }
    }
}
