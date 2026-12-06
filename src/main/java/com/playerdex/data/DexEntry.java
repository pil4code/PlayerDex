package com.playerdex.data;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record DexEntry(UUID uuid, String username, long firstSeen, long lastSeen,
                       long timesSeen, String lastLocation, List<String> photos,
                       boolean favorite, String note, boolean shiny, String capeType, IdentityFacts identity) {
    public DexEntry {
        if (uuid == null || firstSeen < 0 || lastSeen < firstSeen || timesSeen < 1) {
            throw new IllegalArgumentException("Invalid PlayerDex entry");
        }
        if (username == null || username.isBlank()) {
            username = "Unknown player";
        }
        if (lastLocation == null || lastLocation.isBlank()) {
            lastLocation = "unknown";
        }
        // Legacy entries have no photos field. Only accept generated filenames.
        photos = photos == null || photos.isEmpty() ? List.of() : photos.stream()
                .filter(Objects::nonNull).filter(PhotoStore::isPhotoFilename).distinct().toList();
        note = note == null ? "" : note.substring(0, Math.min(note.length(), CollectionSettings.MAX_NOTE_LENGTH));
        identity = identity == null ? IdentityFacts.EMPTY : identity;
        capeType = capeType == null || capeType.isBlank() ? null : capeType;
    }

    public DexEntry(UUID uuid, String username, long firstSeen, long lastSeen, long timesSeen,
                    String lastLocation, List<String> photos) {
        this(uuid, username, firstSeen, lastSeen, timesSeen, lastLocation, photos, false, "", false, null);
    }

    public DexEntry(UUID uuid, String username, long firstSeen, long lastSeen, long timesSeen, String lastLocation,
                    List<String> photos, boolean favorite, String note, boolean shiny, String capeType) {
        this(uuid, username, firstSeen, lastSeen, timesSeen, lastLocation, photos, favorite, note, shiny, capeType, IdentityFacts.EMPTY);
    }

    public DexEntry withIdentity(IdentityFacts facts) {
        return new DexEntry(uuid, username, firstSeen, lastSeen, timesSeen, lastLocation, photos, favorite, note, shiny, capeType, facts);
    }

    public DexEntry withPhotos(List<String> filenames) {
        return new DexEntry(uuid, username, firstSeen, lastSeen, timesSeen, lastLocation, filenames,
                favorite, note, shiny, capeType, identity);
    }

    public DexEntry seenAs(String name, long time, long count) {
        return new DexEntry(uuid, name, firstSeen, Math.max(lastSeen, time), count, lastLocation, photos,
                favorite, note, shiny, capeType, identity);
    }

    public DexEntry withFavorite(boolean value) {
        return new DexEntry(uuid, username, firstSeen, lastSeen, timesSeen, lastLocation, photos,
                value, note, shiny, capeType, identity);
    }

    public DexEntry withNote(String value) {
        return new DexEntry(uuid, username, firstSeen, lastSeen, timesSeen, lastLocation, photos,
                favorite, value, shiny, capeType, identity);
    }

    public DexEntry withCape(String type) {
        return new DexEntry(uuid, username, firstSeen, lastSeen, timesSeen, lastLocation, photos,
                favorite, note, true, type, identity);
    }
}
