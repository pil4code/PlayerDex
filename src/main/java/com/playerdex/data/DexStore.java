package com.playerdex.data;

import com.playerdex.collection.IdentityRarity;
import com.playerdex.collection.Rarity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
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
    private boolean backupNeeded;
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
            SavedDex saved = LocalJson.read(path, SavedDex.class);
            if (saved == null || saved.entries == null || saved.entries.entrySet().stream()
                    .anyMatch(entry -> entry.getValue() == null || !entry.getValue().uuid().equals(entry.getKey()))) {
                throw new IllegalArgumentException("Invalid PlayerDex file");
            }
            store.rarityList.setEditable(Boolean.TRUE.equals(saved.editorMode));
            store.entries.putAll(saved.entries);
            if (saved.me != null && ME.equals(saved.me.uuid())) {
                store.entries.put(ME, saved.me);
            }
            if (saved.photoMetadata != null) {
                saved.photoMetadata.forEach((filename, info) -> {
                    if (filename != null && PhotoStore.isPhotoFilename(filename) && PhotoStore.isShared(filename) && info != null) {
                        store.photoMetadata.put(filename, info);
                    }
                });
            }
            if (saved.lifetimePhotos == null) {
                var shared = new HashSet<String>();
                for (DexEntry entry : store.entries.values()) {
                    for (String photo : entry.photos()) {
                        if (PhotoStore.isShared(photo)) {
                            shared.add(photo);
                        } else {
                            store.lifetimePhotos++;
                        }
                    }
                }
                store.lifetimePhotos += shared.size();
            } else {
                store.lifetimePhotos = Math.max(0, saved.lifetimePhotos);
            }
            if (saved.skinFetch != null) store.skinFetch = saved.skinFetch;
            if (saved.profile != null) store.profile = saved.profile;
            if (saved.skinUnavailable != null) saved.skinUnavailable.forEach((id, time) -> {
                if (!ME.equals(id) && time != null && time > 0 && store.entries.containsKey(id)) store.skinUnavailable.put(id, time);
            });
            store.notifications = !Boolean.FALSE.equals(saved.notifications);
            store.cameraSettings = saved.camera == null ? CameraSettings.DEFAULT : saved.camera;
            store.collectionSettings = saved.collection == null ? CollectionSettings.DEFAULT : saved.collection;
            store.readOnly = saved.formatVersion > FORMAT_VERSION;
            if (store.readOnly) {
                LOGGER.warn("PlayerDex data format {} is newer than this version. The file will not be overwritten.",
                        saved.formatVersion);
            }
            store.dirty = saved.formatVersion < FORMAT_VERSION || saved.camera == null || saved.collection == null
                    || saved.lifetimePhotos == null;
        } catch (NoSuchFileException ignored) {
            store.dirty = true;
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not load PlayerDex from {}", path, exception);
            store.backupNeeded = true;
            store.dirty = true;
        }
        store.save();
        return store;
    }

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
                        info.zoom(), info.timestamp(), info.maxZoom(), info.visibleSubjects(), info.aspect(), info.region(), info.quality());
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

    public synchronized boolean save() {
        if (readOnly) {
            return false;
        }
        if (!dirty) {
            return true;
        }
        try {
            if (backupNeeded) {
                // Until the backup succeeds, keep the original file untouched.
                Path backup = LocalJson.backup(path);
                if (backup != null) {
                    LOGGER.warn("Moved unreadable PlayerDex data to {}", backup);
                }
                backupNeeded = false;
            }
            var playerEntries = new HashMap<>(entries);
            var me = playerEntries.remove(ME);
            LocalJson.write(path, new SavedDex(FORMAT_VERSION, notifications, cameraSettings, collectionSettings, playerEntries,
                    photoMetadata, lifetimePhotos, me, editorMode(), skinFetch, skinUnavailable, profile));
            dirty = false;
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not save PlayerDex to {}", path, exception);
        }
        return !dirty;
    }

    private record SavedDex(int formatVersion, Boolean notifications, CameraSettings camera,
                            CollectionSettings collection, Map<UUID, DexEntry> entries, Map<String, PhotoMetadata> photoMetadata,
                            Long lifetimePhotos, DexEntry me, Boolean editorMode,
                            SkinFetchPreferences skinFetch, Map<UUID, Long> skinUnavailable, ProfileCard profile) {
    }
}
