package com.playerdex.data;

import com.playerdex.collection.IdentityRarity;
import com.playerdex.collection.Rarity;
import com.google.gson.JsonObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

public final class DexStore {
    public static final UUID ME = new UUID(0, 0);
    private static final int FORMAT_VERSION = 6;
    private static final Logger LOGGER = LoggerFactory.getLogger("PlayerDex");

    private final Path path;
    private final Map<UUID, DexEntry> entries = new HashMap<>();
    private final Map<String, PhotoMetadata> photoMetadata = new HashMap<>();
    private CameraSettings cameraSettings = CameraSettings.DEFAULT;
    private CollectionSettings collectionSettings = CollectionSettings.DEFAULT;
    private SkinFetchPreferences skinFetch = SkinFetchPreferences.DEFAULT;
    private ProfileCard profile = ProfileCard.DEFAULT;
    private final Map<UUID, Long> skinUnavailable = new HashMap<>();
    private boolean notifications = true;
    private boolean dirty;
    private final Object writeLock = new Object();
    private long snapshots;
    private long written;
    private boolean backupNeeded;
    private boolean copyNeeded;
    private volatile java.nio.file.Path backupFile;
    private volatile LoadStatus loadStatus = LoadStatus.OK;
    private boolean readOnly;
    private long collectionRevision;
    private long lifetimePhotos;
    private final RarityList rarityList;
    private final Map<UUID, IdentityRarity.Result> rarityCache = new HashMap<>();
    private long listRevision;
    private final java.util.Set<UUID> pendingLocks = new HashSet<>();

    private long skinDeletionRevision;
    public synchronized long skinDeletionRevision() { return skinDeletionRevision; }

    public boolean editorMode() { return rarityList.editable(); }

    public RarityList rarityList() { return rarityList; }

    public synchronized IdentityRarity.Result rarityDetails(DexEntry entry) {
        refreshRules();
        var result = rarityCache.get(entry.uuid());
        if (result == null) {
            result = IdentityRarity.of(entry, rarityList.rules());
            rarityCache.put(entry.uuid(), result);
        }
        return result;
    }

    private void refreshRules() {
        if (rarityList.revision() != listRevision) {
            listRevision = rarityList.revision();
            rarityCache.clear();
            collectionRevision++;
        }
    }

    public synchronized void lockRarityName(UUID id, String name) {
        if (!editorMode() || !rarityList.needsName(id, name) || !pendingLocks.add(id)) return;
        LocalFiles.submit(() -> {
            try { rarityList.lockName(id, name); }
            catch (IOException | RuntimeException failure) { LOGGER.warn("Could not lock the PlayerDex rarity pin", failure); }
            finally { synchronized (this) { pendingLocks.remove(id); } }
            return null;
        });
    }

    public synchronized int rarityColor(Rarity tier) {
        return cameraSettings.preferences().enabled(CameraPreferences.Option.HIGH_CONTRAST) ? 0xFF191919 : tier.color();
    }

    public synchronized Rarity rarity(DexEntry entry) {
        return entry == null ? Rarity.COMMON : rarityDetails(entry).tier();
    }

    private DexStore(Path path) {
        this.path = path;
        rarityList = new RarityList(path.resolveSibling("rarity_list.json"));
    }

    public DexStore emptyPreview(Path path) {
        var preview = new DexStore(path);
        preview.rarityList.setEditable(editorMode());
        return preview;
    }

    synchronized DexStore copyForTour(Path newPath, boolean collection) {
        var copy = new DexStore(newPath);
        copy.cameraSettings = cameraSettings;
        copy.collectionSettings = collectionSettings;
        copy.notifications = notifications;
        copy.rarityList.copyTourRules(rarityList, collection);
        if (collection) {
            copy.entries.putAll(entries);
            copy.photoMetadata.putAll(photoMetadata);
            copy.lifetimePhotos = lifetimePhotos;
            copy.profile = profile;
        }
        return copy;
    }

    void seedTourPhotos(Map<String, PhotoMetadata> metadata) {
        photoMetadata.putAll(metadata);
        lifetimePhotos = metadata.size();
        collectionRevision++;
    }

    public static DexStore load(Path path) {
        DexStore store = new DexStore(path);
        try {
            store.read(readTree(path));
        } catch (NoSuchFileException ignored) {
            store.dirty = true;
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not load PlayerDex from {}", path, exception);
            if (store.readOnly) {
                store.loadStatus = LoadStatus.NEWER;
            } else {
                store.loadStatus = LoadStatus.RESET;
                store.backupNeeded = true;
                store.dirty = true;
            }
        }
        store.save();
        return store;
    }

    /** Reads a file from a backup without ever writing to it. */
    static DexStore readBackup(Path path) throws IOException {
        var store = new DexStore(path);
        try { store.read(readTree(path)); }
        catch (RuntimeException damaged) {
            if (store.readOnly) throw new DexBackup.NewerVersionException();
            throw new IOException("Damaged PlayerDex backup", damaged);
        }
        if (store.readOnly) throw new DexBackup.NewerVersionException();
        return store;
    }

    /** Swaps in a restored Dex. The maintainer flag and the consent to contact Mojang stay as they are on this computer. */
    synchronized boolean replaceWith(DexStore saved) {
        if (readOnly) return false;
        var before = new DexStore(path);
        before.copyContent(this);
        boolean wasDirty = dirty;
        copyContent(saved);
        dirty = true;
        if (!save()) {
            copyContent(before);
            dirty = wasDirty;
            return false;
        }
        rarityCache.clear();
        skinDeletionRevision++;
        collectionRevision++;
        return true;
    }

    private void copyContent(DexStore other) {
        entries.clear(); entries.putAll(other.entries);
        photoMetadata.clear(); photoMetadata.putAll(other.photoMetadata);
        skinUnavailable.clear(); skinUnavailable.putAll(other.skinUnavailable);
        cameraSettings = other.cameraSettings;
        collectionSettings = other.collectionSettings;
        profile = other.profile;
        notifications = other.notifications;
        lifetimePhotos = other.lifetimePhotos;
    }

    private static JsonObject readTree(Path path) throws IOException {
        // Virus scanners and sync tools can briefly lock the file. Do not treat that as damage.
        for (int attempt = 1; ; attempt++) {
            try {
                var tree = LocalJson.read(path, JsonObject.class);
                if (tree == null) throw new IllegalArgumentException("Empty PlayerDex file");
                return tree;
            } catch (NoSuchFileException | CharacterCodingException failure) {
                throw failure;
            } catch (IOException failure) {
                if (attempt == 3) throw failure;
                try { Thread.sleep(100); }
                catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw failure;
                }
            }
        }
    }

    /** Reads each section on its own, so one damaged value cannot discard the rest of the Book. */
    private void read(JsonObject saved) {
        var damaged = new ArrayList<String>();
        Integer version = section(saved, "formatVersion", Integer.class, damaged);
        int formatVersion = version == null ? 0 : version;
        // Decide this first. A newer file must stay untouched even when parts of it cannot be read.
        readOnly = formatVersion > FORMAT_VERSION;
        if (!(saved.get("entries") instanceof JsonObject people)) {
            throw new IllegalArgumentException("Invalid PlayerDex file");
        }
        rarityList.setEditable(Boolean.TRUE.equals(section(saved, "editorMode", Boolean.class, damaged)));
        for (String key : people.keySet()) {
            var entry = section(people, key, DexEntry.class, damaged);
            if (entry != null && entry.uuid().toString().equalsIgnoreCase(key)) entries.put(entry.uuid(), entry);
            else if (entry != null || people.get(key).isJsonNull()) damaged.add(key);
        }
        var me = section(saved, "me", DexEntry.class, damaged);
        if (me != null && ME.equals(me.uuid())) entries.put(ME, me);

        if (saved.get("photoMetadata") instanceof JsonObject metadata) {
            for (String filename : metadata.keySet()) {
                if (!PhotoStore.isPhotoFilename(filename) || !PhotoStore.isShared(filename)) continue;
                var info = section(metadata, filename, PhotoMetadata.class, damaged);
                if (info != null) photoMetadata.put(filename, info);
            }
        }
        Long lifetime = section(saved, "lifetimePhotos", Long.class, damaged);
        lifetimePhotos = lifetime == null ? countPhotos() : Math.max(0, lifetime);

        var fetch = section(saved, "skinFetch", SkinFetchPreferences.class, damaged);
        if (fetch != null) skinFetch = fetch;
        var card = section(saved, "profile", ProfileCard.class, damaged);
        if (card != null) profile = card;
        if (saved.get("skinUnavailable") instanceof JsonObject unavailable) {
            for (String key : unavailable.keySet()) {
                Long time = section(unavailable, key, Long.class, damaged);
                try {
                    UUID id = UUID.fromString(key);
                    if (!ME.equals(id) && time != null && time > 0 && entries.containsKey(id)) skinUnavailable.put(id, time);
                } catch (IllegalArgumentException invalid) { damaged.add(key); }
            }
        }
        notifications = !Boolean.FALSE.equals(section(saved, "notifications", Boolean.class, damaged));
        dropUnknownOptions(saved);
        var camera = section(saved, "camera", CameraSettings.class, damaged);
        cameraSettings = camera == null ? CameraSettings.DEFAULT : camera;
        var collection = section(saved, "collection", CollectionSettings.class, damaged);
        collectionSettings = collection == null ? CollectionSettings.DEFAULT : collection;

        if (readOnly) {
            loadStatus = LoadStatus.NEWER;
            LOGGER.warn("PlayerDex data format {} is newer than this version. The file will not be overwritten.", formatVersion);
        } else if (!damaged.isEmpty()) {
            loadStatus = LoadStatus.REPAIRED;
            copyNeeded = true;
            LOGGER.warn("Skipped {} damaged value(s) in {}", damaged.size(), path);
        }
        dirty = formatVersion < FORMAT_VERSION || camera == null || collection == null || lifetime == null || copyNeeded;
    }

    private static <T> T section(JsonObject parent, String name, Class<T> type, List<String> damaged) {
        var value = parent.get(name);
        if (value == null || value.isJsonNull()) return null;
        try { return LocalJson.convert(value, type); }
        catch (RuntimeException invalid) {
            LOGGER.warn("Skipped damaged PlayerDex data at {}: {}", name, invalid.toString());
            damaged.add(name);
            return null;
        }
    }

    /** Options from other versions would all become the same null enum key, which Gson rejects. */
    private static void dropUnknownOptions(JsonObject saved) {
        if (saved.get("camera") instanceof JsonObject camera && camera.get("preferences") instanceof JsonObject preferences
                && preferences.get("choices") instanceof JsonObject choices) {
            var known = new HashSet<String>();
            for (var option : CameraPreferences.Option.values()) known.add(option.name());
            for (String key : List.copyOf(choices.keySet())) if (!known.contains(key)) choices.remove(key);
        }
    }

    private long countPhotos() {
        long total = 0;
        var shared = new HashSet<String>();
        for (DexEntry entry : entries.values()) for (String photo : entry.photos()) {
            if (PhotoStore.isShared(photo)) shared.add(photo);
            else total++;
        }
        return total + shared.size();
    }

    public LoadStatus loadStatus() { return loadStatus; }

    /** Name of the preserved original after a repair or reset, or null. */
    public String backupName() {
        var file = backupFile;
        return file == null ? null : file.getFileName().toString();
    }

    public enum LoadStatus { OK, REPAIRED, RESET, NEWER }

    public synchronized Path folder() { return path.getParent(); }

    synchronized boolean clearGalleries(UUID owner, boolean forget) {
        if (readOnly) return false;
        var oldEntries = new HashMap<>(entries);
        var oldMetadata = new HashMap<>(photoMetadata);
        var oldUnavailable = new HashMap<>(skinUnavailable);
        boolean previousDirty = dirty;
        if (owner == null) {
            if (forget) entries.clear();
            else entries.replaceAll((id, entry) -> entry.withPhotos(List.of()));
            photoMetadata.clear();
        } else {
            var entry = entries.get(owner);
            if (entry == null) return true;
            if (forget) entries.remove(owner);
            else entries.put(owner, entry.withPhotos(List.of()));
            var retained = new HashSet<String>();
            for (var remaining : entries.values()) retained.addAll(remaining.photos());
            photoMetadata.keySet().retainAll(retained);
            if (forget) photoMetadata.replaceAll((file, info) -> {
                if (!info.subjects().contains(owner)) return info;
                var subjects = info.subjects().stream().filter(id -> !id.equals(owner)).toList();
                if (subjects.isEmpty()) subjects = entries.values().stream().filter(e -> e.photos().contains(file)).map(DexEntry::uuid).toList();
                return new PhotoMetadata(subjects, subjects.contains(info.mainSubject()) ? info.mainSubject() : subjects.getFirst(),
                        info.zoom(), info.timestamp(), info.maxZoom(), info.visibleSubjects(), info.aspect(), info.region(), info.quality(), info.look());
            });
        }
        if (forget) skinUnavailable.keySet().retainAll(entries.keySet());
        dirty = true;
        if (!save()) {
            entries.clear(); entries.putAll(oldEntries);
            photoMetadata.clear(); photoMetadata.putAll(oldMetadata);
            skinUnavailable.clear(); skinUnavailable.putAll(oldUnavailable);
            dirty = previousDirty;
            return false;
        }
        if (forget) {
            rarityCache.clear();
            skinDeletionRevision++;
        }
        collectionRevision++;
        return true;
    }

    public synchronized DexEntry get(UUID uuid) {
        return entries.get(uuid);
    }

    public synchronized void put(DexEntry entry) {
        DexEntry previous = entries.put(entry.uuid(), entry);
        dirty |= !entry.equals(previous);
        if (previous == null || !previous.username().equals(entry.username())) {
            rarityCache.remove(entry.uuid());
        }
        observeCollectionChange(previous, entry);
    }

    /** Applies an edit to the current entry, so it cannot overwrite a photo saved at the same moment. */
    public synchronized void update(UUID id, java.util.function.UnaryOperator<DexEntry> change) {
        var current = entries.get(id);
        if (current != null) put(change.apply(current));
    }

    synchronized boolean commitPhotos(Collection<DexEntry> updates, Map<String, PhotoMetadata> additions, Collection<String> removals) {
        boolean wasDirty = dirty;
        long previousTotal = lifetimePhotos;
        var previous = new HashMap<UUID, DexEntry>();
        for (DexEntry entry : updates) {
            previous.put(entry.uuid(), entries.put(entry.uuid(), entry));
        }
        var removedMetadata = new HashMap<String, PhotoMetadata>();
        for (String filename : removals) {
            PhotoMetadata removed = photoMetadata.remove(filename);
            if (removed != null) {
                removedMetadata.put(filename, removed);
            }
        }
        photoMetadata.putAll(additions);
        lifetimePhotos += Math.min(Long.MAX_VALUE - lifetimePhotos, additions.size());
        dirty = true;
        if (save()) {
            for (var entry : updates) {
                var old = previous.get(entry.uuid());
                if (old == null || !old.username().equals(entry.username())) rarityCache.remove(entry.uuid());
            }
            collectionRevision++;
            return true;
        }
        for (var entry : previous.entrySet()) {
            if (entry.getValue() == null) {
                entries.remove(entry.getKey());
            } else {
                entries.put(entry.getKey(), entry.getValue());
            }
        }
        additions.keySet().forEach(photoMetadata::remove);
        photoMetadata.putAll(removedMetadata);
        lifetimePhotos = previousTotal;
        dirty = wasDirty;
        return false;
    }

    public synchronized Map<String, PhotoMetadata> photoMetadata() {
        return Map.copyOf(photoMetadata);
    }

    synchronized PhotoMetadata photoMetadata(String filename) {
        return photoMetadata.get(filename);
    }

    public synchronized CameraSettings cameraSettings() {
        return cameraSettings;
    }

    public synchronized void updateCameraSettings(CameraSettings settings) {
        cameraSettings = settings;
        dirty = true;
    }

    public synchronized void resetCameraZoom() {
        cameraSettings = cameraSettings.withPreferences(cameraSettings.preferences(), null, true)
                .withCapture(cameraSettings.shutterSound(), cameraSettings.freezeFrame(),
                        cameraSettings.developPreview(), cameraSettings.maxSubjects(), 4);
        dirty = true;
    }

    public synchronized void cycleCameraOption(CameraPreferences.Option option) {
        updateCameraPreferences(cameraSettings.preferences().cycle(option));
    }

    public synchronized void updateCameraPreferences(CameraPreferences preferences) {
        cameraSettings = cameraSettings.withPreferences(preferences, cameraSettings.playerDexZoom(),
                cameraSettings.scaleSensitivity());
        dirty = true;
    }

    public synchronized long lifetimePhotos() {
        return lifetimePhotos;
    }

    public synchronized void updateViewfinder(Boolean zoom, Boolean sensitivity, String style, Boolean grid) {
        var current = cameraSettings;
        cameraSettings = current.withViewfinder(zoom == null ? current.playerDexZoom() : zoom,
                sensitivity == null ? current.scaleSensitivity() : sensitivity,
                style == null ? current.viewfinderStyle() : style, grid == null ? current.thirdsGrid() : grid);
        dirty = true;
    }

    public synchronized CollectionSettings collectionSettings() {
        return collectionSettings;
    }

    public synchronized void toggleAchievementToasts() {
        collectionSettings = new CollectionSettings(!collectionSettings.achievementToasts(),
                collectionSettings.shinySparkles(), collectionSettings.noteMaxLength(), collectionSettings.uiEffects());
        dirty = true;
    }

    public synchronized void toggleUiEffects() {
        collectionSettings = new CollectionSettings(collectionSettings.achievementToasts(),
                collectionSettings.shinySparkles(), collectionSettings.noteMaxLength(), !collectionSettings.uiEffects());
        dirty = true;
    }

    public synchronized Collection<DexEntry> entries() {
        return entries.values().stream().filter(entry -> !ME.equals(entry.uuid())).toList();
    }

    synchronized Collection<DexEntry> galleries() {
        return List.copyOf(entries.values());
    }

    public synchronized long collectionRevision() {
        refreshRules();
        return collectionRevision;
    }

    private void observeCollectionChange(DexEntry before, DexEntry after) {
        if (before == null || before.timesSeen() != after.timesSeen() || before.favorite() != after.favorite()
                || before.note().isBlank() != after.note().isBlank() || !before.username().equals(after.username())
                || !before.photos().equals(after.photos())
                || !Objects.equals(before.featuredPhoto(), after.featuredPhoto())) {
            collectionRevision++;
        }
    }

    public synchronized List<DexEntry> recentEntries() {
        return entries.values().stream()
                .filter(entry -> !ME.equals(entry.uuid()))
                .sorted(Comparator.comparingLong(DexEntry::lastSeen).reversed()
                        .thenComparing(DexEntry::username, String.CASE_INSENSITIVE_ORDER)
                        .thenComparing(DexEntry::uuid))
                .toList();
    }

    public synchronized ProfileCard profile() { return profile; }

    public synchronized void updateProfile(java.util.function.UnaryOperator<ProfileCard> change) {
        var next = change.apply(profile);
        if (!next.equals(profile)) {
            profile = next;
            dirty = true;
        }
    }

    public synchronized SkinFetchPreferences skinFetchPreferences() { return skinFetch; }

    public synchronized void setSkinFetchPreferences(SkinFetchPreferences next) {
        if (next.equals(skinFetch)) return;
        skinFetch = next;
        dirty = true;
    }

    public synchronized Long skinUnavailableAt(UUID id) { return skinUnavailable.get(id); }

    public synchronized void updateSkinAvailability(UUID id, long epoch, Long unavailableAt) {
        if (!entries.containsKey(id) || skinDeletionRevision != epoch) return;
        Long previous = unavailableAt == null ? skinUnavailable.remove(id) : skinUnavailable.put(id, unavailableAt);
        dirty |= !java.util.Objects.equals(previous, unavailableAt);
    }

    public synchronized boolean notificationsEnabled() {
        return notifications;
    }

    public synchronized void toggleNotifications() {
        notifications = !notifications;
        dirty = true;
    }

    /**
     * Copies the data under the store lock and writes it outside that lock, so the game never waits for the disk.
     * Never take the store lock while holding {@code writeLock}. Photo commits already hold the store lock here.
     */
    public boolean save() {
        SavedDex snapshot;
        long ticket;
        synchronized (this) {
            if (readOnly) return false;
            if (!dirty) return true;
            var playerEntries = new HashMap<>(entries);
            var me = playerEntries.remove(ME);
            snapshot = new SavedDex(FORMAT_VERSION, notifications, cameraSettings, collectionSettings, playerEntries,
                    new HashMap<>(photoMetadata), lifetimePhotos, me, editorMode(), skinFetch,
                    new HashMap<>(skinUnavailable), profile);
            ticket = ++snapshots;
            dirty = false;
        }
        synchronized (writeLock) {
            // A later snapshot already contains everything in this one.
            if (ticket < written) return true;
            try {
                preserveOriginal();
                LocalJson.write(path, snapshot);
                written = ticket;
                return true;
            } catch (IOException | RuntimeException exception) {
                LOGGER.warn("Could not save PlayerDex to {}", path, exception);
            }
        }
        synchronized (this) { dirty = true; }
        return false;
    }

    /** Until the backup succeeds, the original file stays untouched. */
    private void preserveOriginal() throws IOException {
        if (!backupNeeded && !copyNeeded) return;
        backupFile = backupNeeded ? LocalJson.backup(path) : LocalJson.copyBackup(path);
        if (backupFile != null) LOGGER.warn("Kept the damaged PlayerDex data as {}", backupFile);
        backupNeeded = copyNeeded = false;
    }

    private record SavedDex(int formatVersion, Boolean notifications, CameraSettings camera,
                            CollectionSettings collection, Map<UUID, DexEntry> entries, Map<String, PhotoMetadata> photoMetadata,
                            Long lifetimePhotos, DexEntry me, Boolean editorMode,
                            SkinFetchPreferences skinFetch, Map<UUID, Long> skinUnavailable, ProfileCard profile) {
    }
}
