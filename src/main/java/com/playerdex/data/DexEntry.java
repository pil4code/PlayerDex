package com.playerdex.data;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

public record DexEntry(UUID uuid, String username, long firstSeen, long lastSeen,
                       long timesSeen, String lastLocation, List<String> photos,
                       boolean favorite, String note, boolean shiny, String capeType, IdentityFacts identity,
                       String featuredPhoto, List<String> formerNames) {
    private static final int MAX_FORMER_NAMES = 20;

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
        featuredPhoto = featuredPhoto != null && photos.contains(featuredPhoto) ? featuredPhoto : null;
        note = note == null ? "" : shorten(note, CollectionSettings.MAX_NOTE_LENGTH);
        identity = identity == null ? IdentityFacts.EMPTY : identity;
        capeType = capeType == null || capeType.isBlank() ? null : capeType;
        formerNames = cleanNames(formerNames, username);
    }

    /** Oldest first, without the current name. Files from before 0.3.0 have no list. */
    private static List<String> cleanNames(List<String> names, String current) {
        if (names == null || names.isEmpty()) return List.of();
        var kept = new java.util.ArrayList<String>();
        for (String name : names) {
            if (name == null || name.isBlank() || name.length() > 64 || name.equalsIgnoreCase(current)) continue;
            kept.removeIf(name::equalsIgnoreCase);
            kept.add(name);
        }
        return List.copyOf(kept.subList(Math.max(0, kept.size() - MAX_FORMER_NAMES), kept.size()));
    }

    /** Never leaves half of an emoji at the end. */
    private static String shorten(String text, int limit) {
        if (text.length() <= limit) return text;
        return text.substring(0, Character.isHighSurrogate(text.charAt(limit - 1)) ? limit - 1 : limit);
    }

    public DexEntry(UUID uuid, String username, long firstSeen, long lastSeen, long timesSeen,
                    String lastLocation, List<String> photos) {
        this(uuid, username, firstSeen, lastSeen, timesSeen, lastLocation, photos, false, "", false, null);
    }

    public DexEntry(UUID uuid, String username, long firstSeen, long lastSeen, long timesSeen, String lastLocation,
                    List<String> photos, boolean favorite, String note, boolean shiny, String capeType) {
        this(uuid, username, firstSeen, lastSeen, timesSeen, lastLocation, photos, favorite, note, shiny, capeType, IdentityFacts.EMPTY);
    }

    public DexEntry(UUID uuid, String username, long firstSeen, long lastSeen, long timesSeen, String lastLocation,
                    List<String> photos, boolean favorite, String note, boolean shiny, String capeType, IdentityFacts identity) {
        this(uuid, username, firstSeen, lastSeen, timesSeen, lastLocation, photos, favorite, note, shiny, capeType, identity, null);
    }

    public DexEntry(UUID uuid, String username, long firstSeen, long lastSeen, long timesSeen, String lastLocation,
                    List<String> photos, boolean favorite, String note, boolean shiny, String capeType, IdentityFacts identity,
                    String featuredPhoto) {
        this(uuid, username, firstSeen, lastSeen, timesSeen, lastLocation, photos, favorite, note, shiny, capeType, identity,
                featuredPhoto, List.of());
    }

    public DexEntry withFeaturedPhoto(String filename) {
        return new DexEntry(uuid, username, firstSeen, lastSeen, timesSeen, lastLocation, photos,
                favorite, note, shiny, capeType, identity, filename, formerNames);
    }

    public String portrait() {
        return featuredPhoto != null ? featuredPhoto : photos.isEmpty() ? null : photos.getLast();
    }

    public DexEntry withIdentity(IdentityFacts facts) {
        return new DexEntry(uuid, username, firstSeen, lastSeen, timesSeen, lastLocation, photos, favorite, note, shiny, capeType, facts, featuredPhoto, formerNames);
    }

    public DexEntry withPhotos(List<String> filenames) {
        return new DexEntry(uuid, username, firstSeen, lastSeen, timesSeen, lastLocation, filenames,
                favorite, note, shiny, capeType, identity, featuredPhoto, formerNames);
    }

    public DexEntry seenAs(String name, long time, long count) {
        var names = formerNames;
        if (name != null && !name.isBlank() && !name.equalsIgnoreCase(username) && !username.equals("Unknown player")) {
            names = new java.util.ArrayList<>(formerNames);
            names.add(username);
        }
        return new DexEntry(uuid, name, firstSeen, Math.max(lastSeen, time), count, lastLocation, photos,
                favorite, note, shiny, capeType, identity, featuredPhoto, names);
    }

    public DexEntry withFavorite(boolean value) {
        return new DexEntry(uuid, username, firstSeen, lastSeen, timesSeen, lastLocation, photos,
                value, note, shiny, capeType, identity, featuredPhoto, formerNames);
    }

    public DexEntry withNote(String value) {
        return new DexEntry(uuid, username, firstSeen, lastSeen, timesSeen, lastLocation, photos,
                favorite, value, shiny, capeType, identity, featuredPhoto, formerNames);
    }

    public DexEntry withCape(String type) {
        return new DexEntry(uuid, username, firstSeen, lastSeen, timesSeen, lastLocation, photos,
                favorite, note, true, type, identity, featuredPhoto, formerNames);
    }
}
