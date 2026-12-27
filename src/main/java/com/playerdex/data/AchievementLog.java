package com.playerdex.data;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

public final class AchievementLog {
    private static final Logger LOGGER = LoggerFactory.getLogger("PlayerDex");
    private final Path path;
    private final Map<String, Long> unlocks = new HashMap<>();
    private final java.util.Set<String> fresh = new java.util.HashSet<>();
    private long revision;
    private boolean dirty;
    private boolean backupNeeded;

    private AchievementLog(Path path) {
        this.path = path;
    }

    public static AchievementLog load(Path path) {
        var log = new AchievementLog(path);
        try {
            log.read(path);
        } catch (NoSuchFileException ignored) {
            // Create this file when the first achievement unlocks.
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not read PlayerDex achievements", exception);
            log.backupNeeded = true;
            log.dirty = true;
            log.save();
        }
        return log;
    }

    private void read(Path file) throws IOException {
        SavedAchievements saved = LocalJson.read(file, SavedAchievements.class);
        if (saved == null || saved.unlocks == null
                || saved.unlocks.entrySet().stream().anyMatch(entry -> entry.getKey().isBlank()
                        || entry.getValue() == null || entry.getValue() <= 0)) {
            throw new IOException("Invalid PlayerDex achievement data");
        }
        unlocks.putAll(saved.unlocks);
        if (saved.fresh != null) saved.fresh.stream().filter(unlocks::containsKey).forEach(fresh::add);
    }

    /** Reads a file from a backup without ever writing to it. */
    static AchievementLog readBackup(Path file) throws IOException {
        var log = new AchievementLog(file);
        try { log.read(file); }
        catch (RuntimeException damaged) { throw new IOException("Damaged PlayerDex achievements", damaged); }
        return log;
    }

    synchronized void replaceWith(AchievementLog saved) {
        unlocks.clear(); unlocks.putAll(saved.unlocks);
        fresh.clear(); fresh.addAll(saved.fresh);
        revision++;
        dirty = true;
    }

    synchronized AchievementLog copyForTour(Path destination, boolean collection) {
        var copy = new AchievementLog(destination);
        if (collection) {
            copy.unlocks.putAll(unlocks);
            copy.fresh.addAll(fresh);
        }
        return copy;
    }

    public synchronized Long unlockedAt(String id) {
        return unlocks.get(id);
    }

    public synchronized boolean unlock(String id, long time) {
        if (unlocks.putIfAbsent(id, time) != null) {
            return false;
        }
        fresh.add(id);
        revision++;
        dirty = true;
        return true;
    }

    public synchronized long revision() { return revision; }

    public synchronized boolean isFresh(String id) { return fresh.contains(id); }

    public synchronized void markSeen(String id) { if (fresh.remove(id)) dirty = true; }

    public synchronized void save() {
        if (!dirty) {
            return;
        }
        try {
            if (backupNeeded) {
                Path backup = LocalJson.backup(path);
                if (backup != null) {
                    LOGGER.warn("Moved unreadable PlayerDex achievements to {}", backup);
                }
                backupNeeded = false;
            }
            LocalJson.write(path, new SavedAchievements(unlocks, fresh));
            dirty = false;
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Could not save PlayerDex achievements", exception);
        }
    }

    private record SavedAchievements(Map<String, Long> unlocks, java.util.Set<String> fresh) {
    }
}
