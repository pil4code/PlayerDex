package com.playerdex.data;

import com.playerdex.collection.Achievement;
import com.playerdex.collection.Rarity;
import com.playerdex.tracking.EncounterTracker;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

/** Owns the only writable stores used by tour screens. */
public final class TourData implements AutoCloseable {
    public enum Dataset { REAL, STRESS, EMPTY }
    private final Path root;
    public final DexStore dex;
    public final PhotoStore photos;
    public final AchievementLog awards;
    public final EncounterTracker tracker;

    private TourData(Path root, DexStore source, AchievementLog awards, boolean real) {
        this.root = root;
        dex = source.copyForTour(root.resolve("dex.json"), real);
        photos = new PhotoStore(root.resolve("photos"), dex);
        this.awards = awards.copyForTour(root.resolve("achievements.json"), real);
        tracker = new EncounterTracker(dex);
    }

    public static TourData prepare(Dataset dataset, DexStore source, PhotoStore photos, AchievementLog awards) throws IOException {
        // A freshly reserved OS temp directory gives every screen and worker an independent path.
        Path root = Files.createTempDirectory("playerdex-tour-");
        var copy = new TourData(root, source, awards, dataset == Dataset.REAL);
        try {
            if (dataset == Dataset.REAL) {
                for (var photo : photos.all()) copyFile(photos.path(photo.owner(), photo.filename()),
                        copy.photos.path(photo.owner(), photo.filename()));
                var skins = source.folder().resolve("skins");
                if (Files.isDirectory(skins, LinkOption.NOFOLLOW_LINKS)) {
                    try (var files = Files.list(skins)) {
                        for (var file : files.filter(path -> path.getFileName().toString().matches("[a-fA-F0-9-]{36}[.]png")).toList()) {
                            copyFile(file, root.resolve("skins").resolve(file.getFileName()));
                        }
                    }
                }
            } else if (dataset == Dataset.STRESS) {
                copy.seedStress();
            }
            return copy;
        } catch (IOException | RuntimeException failure) {
            try { copy.close(); } catch (IOException cleanup) { failure.addSuppressed(cleanup); }
            throw failure;
        }
    }

    public AchievementLog lockedAwards() {
        return AchievementLog.load(root.resolve("locked-preview.json"));
    }

    private static void copyFile(Path source, Path destination) throws IOException {
        if (!Files.isRegularFile(source, LinkOption.NOFOLLOW_LINKS)) return;
        Files.createDirectories(destination.getParent());
        Files.copy(source, destination);
    }

    private void seedStress() throws IOException {
        dex.rarityList().reload();
        long now = System.currentTimeMillis();
        var metadata = new HashMap<String, PhotoMetadata>();
        var tags = List.of("preview-first", "preview-second", "preview-third", "preview-fourth");
        for (int i = 0; i < tags.size(); i++) {
            dex.rarityList().setTag(new RarityList.TagDefinition(tags.get(i), "Wide test tag " + (i + 1),
                    RarityList.COLORS.get(i + 1), RarityList.ICONS.get(i + 1)));
        }
        var selfieFiles = new ArrayList<String>();
        for (int i = 0; i < 5000; i++) {
            var id = new UUID(0x4000, 0x8000000000000000L + i + 1);
            String name = switch (i) {
                case 0 -> "WWWWWWWWWWWWWWWW";
                case 1 -> "iiiiiiiiiiiiiiii";
                case 2 -> "Long_Name_012345";
                default -> String.format(Locale.ROOT, "Viewer_%08d", i);
            };
            List<String> files = List.of();
            if (i < 600) {
                var aspect = PhotoAspect.values()[i % PhotoAspect.values().length];
                String filename = "shared-" + new UUID(0x4000, 0x8000000000580000L + i) + ".png";
                files = List.of(filename);
                var subjects = i % 12 == 0 ? List.of(id, DexStore.ME) : List.of(id);
                if (subjects.size() == 2) selfieFiles.add(filename);
                var file = photos.path(id, filename);
                Files.createDirectories(file.getParent());
                var scene = new BufferedImage(Math.round(170 * (float) aspect.ratio()), 170, BufferedImage.TYPE_INT_RGB);
                var g = scene.createGraphics();
                try {
                    g.setPaint(new GradientPaint(0, 0, Color.getHSBColor(i / 600f, .44f, .87f),
                            scene.getWidth(), 170, new Color(0x273343)));
                    g.fillRect(0, 0, scene.getWidth(), 170);
                } finally { g.dispose(); }
                var paper = new BufferedImage(scene.getWidth() + 14, scene.getHeight() + 32, BufferedImage.TYPE_INT_RGB);
                var print = paper.createGraphics();
                try {
                    print.setColor(new Color(0xFFF9EE));
                    print.fillRect(0, 0, paper.getWidth(), paper.getHeight());
                    print.drawImage(scene, 7, 7, null);
                } finally { print.dispose(); }
                if (!ImageIO.write(paper, "PNG", file.toFile())) throw new IOException("PNG writer unavailable");
                metadata.put(filename, new PhotoMetadata(subjects, id, i % 2 + 1, now - i * 1000L, false,
                        subjects.size(), aspect, new PhotoPaper.Region(7, 7, scene.getWidth(), scene.getHeight()), PhotoQuality.LOW));
            }
            var entry = new DexEntry(id, name, now - 90_000_000L - i, now - i * 1000L, i % 137 + 1, "unknown", files);
            if (i == 0) {
                entry = entry.withFavorite(true).withNote("A long note for the wide-name entry. Check that the note stays within the page and that its editing controls stay visible. ".repeat(2));
                dex.rarityList().update(new RarityList.Ref(id, name),
                        row -> new RarityList.Player(id, name, Rarity.EPIC, "", tags));
            }
            dex.put(entry);
        }
        dex.put(new DexEntry(DexStore.ME, "Self", now, now, 1, "unknown", selfieFiles));
        dex.seedTourPhotos(metadata);
        for (int i = 0; i < Achievement.DEFINITIONS.size(); i += 2) awards.unlock(Achievement.DEFINITIONS.get(i).id(), now - i * 1000L);
    }

    @Override public void close() throws IOException {
        // walk does not follow symbolic links, and root is always our reserved directory.
        try (var paths = Files.walk(root)) {
            for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) Files.deleteIfExists(path);
        }
    }
}
