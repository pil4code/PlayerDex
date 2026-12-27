package com.playerdex.data;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Pattern;

public final class PhotoStore {
    public static final int WIDTH = 256;
    public static final int HEIGHT = 320;

    private static final Logger LOGGER = LoggerFactory.getLogger("PlayerDex");
    private static final Pattern FILENAME = Pattern.compile("(?:[0-9]{1,19}|shared-[0-9a-f-]{36})\\.png");
    private final Path root;
    private final DexStore dex;

    public PhotoStore(Path root, DexStore dex) {
        this.root = root;
        this.dex = dex;
    }

    static boolean isPhotoFilename(String filename) {
        return FILENAME.matcher(filename).matches();
    }

    public Path path(UUID player, String filename) {
        if (!isPhotoFilename(filename)) {
            throw new IllegalArgumentException("Invalid PlayerDex photo filename");
        }
        return root.resolve(isShared(filename) ? "shared" : player.toString()).resolve(filename);
    }

    static boolean isShared(String filename) {
        return filename.startsWith("shared-");
    }

    public PhotoMetadata metadata(UUID player, String filename) {
        if (isShared(filename)) {
            return dex.photoMetadata(filename);
        }
        if (!isPhotoFilename(filename)) {
            return null;
        }
        long time;
        try {
            time = Long.parseLong(filename.substring(0, filename.length() - 4));
        } catch (NumberFormatException ignored) {
            time = 0;
        }
        // Phase 2/3 files remain where they are. Their gallery owner is the
        // sole subject and their original zoom was not recorded.
        return new PhotoMetadata(List.of(player), player, 1, time, false, 1);
    }

    public void applyConfiguredLimit() {
        synchronized (dex) { trimGalleries(); }
    }

    private void trimGalleries() {
        var updates = new HashMap<UUID, DexEntry>();
        var expired = new ArrayList<Link>();
        for (DexEntry entry : dex.galleries()) {
            DexEntry kept = trim(entry, expired);
            if (kept != entry) {
                updates.put(entry.uuid(), kept);
            }
        }
        if (!updates.isEmpty()) {
            try {
                commit(updates, Map.of(), expired);
            } catch (IOException failure) {
                LOGGER.warn("Could not apply PlayerDex photo limits", failure);
            }
        }
    }

    public void add(List<Subject> subjects, long time, double zoom, boolean maxZoom, int visibleSubjects,
                    BufferedImage image) throws IOException {
        add(subjects, time, zoom, maxZoom, visibleSubjects, PhotoAspect.ORIGINAL, image);
    }

    public void add(List<Subject> subjects, long time, double zoom, boolean maxZoom, int visibleSubjects,
                    PhotoAspect aspect, BufferedImage image) throws IOException {
        add(subjects, time, zoom, maxZoom, visibleSubjects, aspect, image, null, null);
    }

    public void add(List<Subject> subjects, long time, double zoom, boolean maxZoom, int visibleSubjects,
                    PhotoAspect aspect, BufferedImage image, PhotoPaper.Region region, PhotoQuality quality) throws IOException {
        add(subjects, time, zoom, maxZoom, visibleSubjects, aspect, image, region, quality, PhotoLook.NATURAL);
    }

    public void add(List<Subject> subjects, long time, double zoom, boolean maxZoom, int visibleSubjects, PhotoAspect aspect,
                    BufferedImage image, PhotoPaper.Region region, PhotoQuality quality, PhotoLook look) throws IOException {
        if (subjects.isEmpty()) {
            throw new IllegalArgumentException("A PlayerDex photo needs a subject");
        }
        UUID mainSubject = subjects.getFirst().uuid;
        String filename = "shared-" + UUID.randomUUID() + ".png";
        Path destination = path(mainSubject, filename);
        Path directory = destination.getParent();
        Files.createDirectories(directory);
        var metadata = new PhotoMetadata(subjects.stream().map(Subject::uuid).distinct().toList(), mainSubject,
                zoom, time, maxZoom, visibleSubjects, aspect, region, quality, look);
        Path temporary = Files.createTempFile(directory, "photo-", ".tmp");
        try {
            if (!ImageIO.write(image, "PNG", temporary.toFile())) {
                throw new IOException("PNG writer is unavailable");
            }
            long limit = storageLimitBytes();
            if (limit != Long.MAX_VALUE) {
                long size = Files.size(temporary);
                if (size > limit - usage()[1]) {
                    lastRejectedSize = size;
                    throw new StorageLimitException();
                }
            }
            lastRejectedSize = 0;
            try {
                Files.move(temporary, destination, java.nio.file.StandardCopyOption.ATOMIC_MOVE);
            } catch (java.nio.file.AtomicMoveNotSupportedException unsupported) {
                Files.move(temporary, destination);
            }
        } finally {
            Files.deleteIfExists(temporary);
        }

        try {
            synchronized (dex) {
                var updates = new HashMap<UUID, DexEntry>();
                var expired = new ArrayList<Link>();
                for (Subject subject : subjects) {
                    if (updates.containsKey(subject.uuid)) {
                        continue;
                    }
                    DexEntry existing = dex.get(subject.uuid);
                    DexEntry entry = existing == null
                            ? new DexEntry(subject.uuid, subject.name, time, time, 1, "unknown", List.of())
                            : existing.seenAs(subject.name, time, existing.timesSeen());
                    var links = new ArrayList<>(entry.photos());
                    links.add(filename);
                    updates.put(subject.uuid, trim(entry.withPhotos(links), expired));
                }
                commit(updates, Map.of(filename, metadata), expired);
            }
        } catch (IOException failure) {
            removeFile(mainSubject, filename);
            throw failure;
        }
    }

    public boolean delete(UUID player, String filename) throws IOException {
        synchronized (dex) { return unlink(player, filename); }
    }

    private boolean unlink(UUID player, String filename) throws IOException {
        DexEntry entry = dex.get(player);
        if (entry == null || !entry.photos().contains(filename)) {
            return true;
        }
        List<String> remaining = entry.photos().stream().filter(photo -> !photo.equals(filename)).toList();
        return commit(Map.of(player, entry.withPhotos(remaining)), Map.of(), List.of(new Link(player, filename)));
    }

    public PhotoDisplayQuality displayQuality() {
        return PhotoDisplayQuality.from(dex.cameraSettings().preferences());
    }

    public long storageLimitBytes() {
        String cap = dex.cameraSettings().preferences().get(CameraPreferences.Option.STORAGE_CAP);
        return cap.equals("unlimited") ? Long.MAX_VALUE : Long.parseLong(cap) * 1048576L;
    }

    private volatile long lastRejectedSize;

    public boolean storageFull(long usedBytes) {
        return usedBytes >= storageLimitBytes() || storageLimitBytes() - usedBytes < lastRejectedSize;
    }

    public long[] usage() throws IOException {
        long count = 0, bytes = 0;
        if (Files.exists(root)) try (var files = Files.walk(root)) {
            var iterator = files.iterator();
            while (iterator.hasNext()) {
                Path file = iterator.next();
                if (Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS) && file.toString().endsWith(".png")) {
                    count++;
                    bytes = Math.addExact(bytes, Files.size(file));
                }
            }
        }
        return new long[]{count, bytes};
    }

    public boolean clear(UUID owner, boolean forgetEntries) throws IOException {
        var obsolete = new HashSet<Path>();
        synchronized (dex) {
            for (var entry : dex.galleries()) {
                if (owner == null || owner.equals(entry.uuid()))
                    for (var file : entry.photos()) obsolete.add(path(entry.uuid(), file));
            }
            if (!dex.clearGalleries(owner, forgetEntries)) return false;
            for (var entry : dex.galleries())
                for (var file : entry.photos()) obsolete.remove(path(entry.uuid(), file));
        }
        // A previous crash may have left an unlinked PNG. Only the explicit
        // all-photos action includes those files, within the managed photo tree.
        if (owner == null && Files.isDirectory(root)) try (var paths = Files.walk(root)) {
            paths.filter(p -> Files.isRegularFile(p, java.nio.file.LinkOption.NOFOLLOW_LINKS))
                    .filter(p -> isPhotoFilename(p.getFileName().toString())).forEach(obsolete::add);
        }
        if (forgetEntries) new com.playerdex.skin.SkinDisk(dex).clear(owner);
        for (var file : obsolete) Files.deleteIfExists(file);
        return true;
    }

    public List<SavedPhoto> all() {
        var unique = new java.util.LinkedHashMap<String, SavedPhoto>();
        synchronized (dex) {
            for (var entry : dex.galleries()) for (String filename : entry.photos()) {
                var info = metadata(entry.uuid(), filename);
                if (info == null) continue;
                var shot = new SavedPhoto(entry.uuid(), filename, info);
                unique.putIfAbsent(shot.key(), shot);
                if (isShared(filename) && entry.uuid().equals(info.mainSubject())) unique.put(shot.key(), shot);
            }
        }
        return List.copyOf(unique.values());
    }

    public SavedPhoto latest() {
        SavedPhoto latest = null;
        for (var entry : dex.galleries()) {
            for (String filename : entry.photos()) {
                var info = metadata(entry.uuid(), filename);
                if (info != null && (latest == null || info.timestamp() > latest.metadata.timestamp()
                        || (filename.equals(latest.filename) && entry.uuid().equals(info.mainSubject())))) {
                    latest = new SavedPhoto(entry.uuid(), filename, info);
                }
            }
        }
        return latest;
    }

    public boolean deleteCapture(SavedPhoto photo) throws IOException {
        synchronized (dex) { return unlinkCapture(photo); }
    }

    private boolean unlinkCapture(SavedPhoto photo) throws IOException {
        if (!isShared(photo.filename)) {
            return delete(photo.owner, photo.filename);
        }
        var updates = new HashMap<UUID, DexEntry>();
        var expired = new ArrayList<Link>();
        for (var entry : dex.galleries()) {
            if (entry.photos().contains(photo.filename)) {
                updates.put(entry.uuid(), entry.withPhotos(entry.photos().stream()
                        .filter(filename -> !filename.equals(photo.filename)).toList()));
                expired.add(new Link(entry.uuid(), photo.filename));
            }
        }
        return !updates.isEmpty() && commit(updates, Map.of(), expired);
    }

    public record SavedPhoto(UUID owner, String filename, PhotoMetadata metadata) {
        public String key() { return isShared(filename) ? filename : owner + "/" + filename; }
    }

    private DexEntry trim(DexEntry entry, List<Link> expired) {
        int size = entry.photos().size();
        if (DexStore.ME.equals(entry.uuid())) return entry;
        int max = dex.cameraSettings().maxPhotosPerPlayer();
        int excess = size - max;
        if (excess <= 0) {
            return entry;
        }
        entry.photos().subList(0, excess).forEach(old -> expired.add(new Link(entry.uuid(), old)));
        return entry.withPhotos(entry.photos().subList(excess, size));
    }

    private boolean commit(Map<UUID, DexEntry> updates, Map<String, PhotoMetadata> additions, List<Link> expired)
            throws IOException {
        Set<String> orphaned = new HashSet<>();
        expired.stream().map(Link::filename).filter(PhotoStore::isShared).forEach(orphaned::add);
        if (!orphaned.isEmpty()) {
            for (DexEntry saved : dex.galleries()) {
                orphaned.removeAll(updates.getOrDefault(saved.uuid(), saved).photos());
            }
            updates.values().forEach(entry -> orphaned.removeAll(entry.photos()));
        }
        // Save every gallery link and its metadata in one JSON transaction.
        // An image is removed only after this write succeeds.
        if (!dex.commitPhotos(updates.values(), additions, orphaned)) {
            throw new IOException("Could not update dex.json");
        }
        boolean removed = true;
        Set<String> processed = new HashSet<>();
        for (Link link : expired) {
            if (!isShared(link.filename) || (orphaned.contains(link.filename) && processed.add(link.filename))) {
                removed &= removeFile(link.player, link.filename);
            }
        }
        return removed;
    }

    private boolean removeFile(UUID player, String filename) {
        try {
            Files.deleteIfExists(path(player, filename));
            return true;
        } catch (IOException | SecurityException exception) {
            LOGGER.warn("Could not remove photo {}/{}", player, filename, exception);
            return false;
        }
    }

    public boolean uiEffects() { return dex.collectionSettings().uiEffects(); }

    public static final class StorageLimitException extends IOException {}

    public record Subject(UUID uuid, String name) {
    }

    private record Link(UUID player, String filename) {
    }
}
