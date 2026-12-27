package com.playerdex.data;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.ByteBuffer;
import javax.imageio.ImageIO;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import com.playerdex.collection.DexStats;

public final class PhotoStoreTests {
    private static final UUID PLAYER = UUID.fromString("0b22c35e-1b9c-4ea1-b8da-dff780b33954");
    private static final UUID OTHER = UUID.fromString("dbf867cd-8350-423a-aab7-94d872cf704d");

    private PhotoStoreTests() {
    }

    public static void run() throws IOException {
        Path root = Files.createTempDirectory("playerdex-test-");
        try {
            legacyMigration(root.resolve("legacy"));
            photoLimit(root.resolve("limit"));
            collectionMigration(root.resolve("collection"));
            photoOutput(root.resolve("output"));
            displayQuality();
            formerNames(root.resolve("names"));
            BackupTests.run(root.resolve("backup"));
            shareCard(root.resolve("card"));
            looks();
            releaseSafety(root.resolve("release-check"));
            RarityListTests.run(root.resolve("identity"));
            com.playerdex.editor.EditorLookupTests.run(root.resolve("editor"));
            profile(root.resolve("profile"));
            portraits(root.resolve("portraits"));
            tourIsolation(root.resolve("tour"));
            com.playerdex.skin.SkinFetchTests.run(root.resolve("skin"));
        } finally {
            try (var paths = Files.walk(root)) {
                for (Path path : paths.sorted(Comparator.reverseOrder()).toList()) {
                    Files.delete(path);
                }
            }
        }
    }

    private static void looks() {
        int skin = 0xFFC89678, white = 0xFFFFFFFF, black = 0xFF000000;
        expect(PhotoLook.NATURAL.develop(skin) == skin, "Natural photos keep their pixels");
        for (var look : PhotoLook.values()) for (int pixel : new int[]{skin, white, black, 0xFF00FF00}) {
            expect(look.develop(pixel) >>> 24 == 255, "Developed photos stay opaque");
        }
        int mono = PhotoLook.MONO.develop(skin);
        expect((mono & 255) == ((mono >>> 8) & 255) && (mono & 255) == ((mono >>> 16) & 255), "Black and white has no color");
        expect(PhotoLook.MONO.develop(black) == black && PhotoLook.MONO.develop(white) == white, "Black and white keeps its extremes");
        int warm = PhotoLook.WARM.develop(0xFF808080);
        expect(((warm >>> 16) & 255) > (warm & 255), "Warm photos lean to red");
        expect((PhotoLook.FADED.develop(black) & 255) > 20, "Faded photos have no deep black");
    }

    private static void shareCard(Path root) throws IOException {
        Files.createDirectories(root);
        var content = new ShareCard.Content("Long_Name_012345", "A motto that is far too long for the space beside a photo", "Legendary",
                0xFF985412, List.of(new ShareCard.Chip("Friend", 0xFFD9C19A), new ShareCard.Chip("\u30d7\u30ec\u30a4\u30e4\u30fc", 0xFFD9C19A)),
                List.of(new ShareCard.Stat("Encounters", "1,234")), 0xFF895F49, 0xFFE8CDA5);
        var plain = new ShareCard(null).draw(content, null, false, null);
        var full = new ShareCard(null).draw(content, new int[64 * 64], true, new BufferedImage(400, 300, BufferedImage.TYPE_INT_RGB));
        expect(plain.getWidth() == ShareCard.WIDTH && full.getHeight() == ShareCard.HEIGHT && plain.getRGB(960, 310) != full.getRGB(960, 310),
                "A card draws with and without skin, letters and photo");
        var source = root.resolve("card.png");
        ImageIO.write(full, "PNG", source.toFile());
        var saved = PhotoExport.save(source, root, "PlayerDex-card-../a b", 0);
        expect(saved.getParent().equals(root.resolve(PhotoExport.DIRECTORY)) && saved.getFileName().toString().startsWith("PlayerDex-card-a_b-"),
                "A name cannot move the exported card: " + saved);
    }

    private static void formerNames(Path root) throws IOException {
        var dex = DexStore.load(root.resolve("dex.json"));
        dex.put(new DexEntry(PLAYER, "First", 1, 2, 1, "unknown", List.of()));
        dex.update(PLAYER, entry -> entry.seenAs("first", 3, 1).seenAs("Second", 4, 2).seenAs("Second", 5, 2).withFavorite(true)
                .withNote("hub").withPhotos(List.of("5.png")).withFeaturedPhoto("5.png").withIdentity(null).withCape("x"));
        expect(dex.get(PLAYER).formerNames().equals(List.of("first")), "A rename keeps the old name through every edit");
        dex.update(PLAYER, entry -> entry.seenAs("First", 6, 2));
        expect(dex.get(PLAYER).formerNames().equals(List.of("Second")), "Changing back never lists the current name");
        dex.save();
        expect(DexStore.load(root.resolve("dex.json")).get(PLAYER).formerNames().equals(List.of("Second")), "Old names are saved");
        var found = com.playerdex.collection.EntryQuery.find(dex, "seco", new com.playerdex.collection.FilterSet(),
                com.playerdex.collection.EntryQuery.Sort.RECENT);
        expect(found.size() == 1 && found.getFirst().username().equals("First"), "Search finds a player by an old name");
        var many = dex.get(PLAYER);
        for (int i = 0; i < 40; i++) many = many.seenAs("Name" + i, 7, 2);
        expect(many.formerNames().size() == 20 && many.formerNames().getLast().equals("Name38"), "The newest twenty old names are kept");
        expect(new DexEntry(PLAYER, null, 1, 2, 1, "unknown", List.of()).seenAs("Known", 3, 1).formerNames().isEmpty(),
                "A placeholder is not an old name");
    }

    private static void tourIsolation(Path root) throws IOException {
        var source = DexStore.load(root.resolve("dex.json"));
        var sourceLog = AchievementLog.load(root.resolve("achievements.json"));
        var photos = new PhotoStore(root.resolve("photos"), source);
        photos.add(List.of(new PhotoStore.Subject(PLAYER, "TourFixture")), 1234L, 1, false,
                1, new BufferedImage(32, 24, BufferedImage.TYPE_INT_RGB));
        var original = Files.readAllBytes(root.resolve("dex.json"));
        var emptyOptions = com.playerdex.screen.ScreenshotTour.Options.parse("png empty full");
        expect(emptyOptions.full() && emptyOptions.lossless() && emptyOptions.dataset() == TourData.Dataset.EMPTY,
                "Tour flags compose in any order");
        try {
            com.playerdex.screen.ScreenshotTour.Options.parse("stress empty");
            throw new AssertionError("Conflicting tour fixtures were accepted");
        } catch (IllegalArgumentException expected) { }
        Path temporary;
        try (var preview = TourData.prepare(TourData.Dataset.REAL, source, photos, sourceLog)) {
            temporary = preview.dex.folder();
            expect(!temporary.equals(source.folder()) && preview.dex.entries().size() == 1,
                    "Real tour opens a temporary copy of the current catalog");
            var shot = preview.photos.all().getFirst();
            expect(preview.photos.deleteCapture(shot), "Tour photo can be removed inside its independent store");
            expect(photos.all().size() == 1 && java.util.Arrays.equals(original, Files.readAllBytes(root.resolve("dex.json"))),
                    "Tour changes cannot affect the original collection");
        }
        expect(Files.notExists(temporary), "The tour deletes its own temporary data");
        try (var preview = TourData.prepare(TourData.Dataset.EMPTY, source, photos, sourceLog)) {
            expect(preview.dex.entries().isEmpty() && preview.photos.all().isEmpty() &&
                    preview.dex.rarityList().rules().tags().isEmpty(), "Empty tour has no entries, photos, or tag definitions");
        }
    }

    private static void portraits(Path dir) throws IOException {
        var path = dir.resolve("dex.json");
        var dex = DexStore.load(path);
        var old = new DexEntry(PLAYER, "Portrait", 1, 2, 1, "unknown", List.of("111.png", "222.png"));
        expect(old.portrait().equals("222.png"), "Legacy entries use the latest photo");
        dex.put(old.withFeaturedPhoto("111.png").seenAs("Renamed", 3, 2));
        expect(dex.save() && DexStore.load(path).get(PLAYER).portrait().equals("111.png"),
                "Featured photo persists through a rename and reload");
        var after = dex.get(PLAYER).withPhotos(List.of("222.png"));
        expect(after.featuredPhoto() == null && after.portrait().equals("222.png"), "Removed portrait falls back to latest");
        var card = ProfileCard.DEFAULT.withPhoto("");
        expect("".equals(card.featuredPhoto()) && ProfileCard.DEFAULT.withPhoto("../dex.json").featuredPhoto() == null,
                "A cleared profile photo is not the same as never choosing one");
        expect(after.withFeaturedPhoto("../dex.json").featuredPhoto() == null, "Outside paths cannot be featured");
    }

    private static void releaseSafety(Path dir) throws IOException {
        var store = DexStore.load(dir.resolve("dex.json"));
        var photos = new PhotoStore(dir.resolve("photos"),store);
        var both = List.of(new PhotoStore.Subject(PLAYER,"One"),new PhotoStore.Subject(OTHER,"Two"));
        var image = new BufferedImage(8,8,BufferedImage.TYPE_INT_RGB);
        photos.add(both,100,1,false,2,image);
        var file = store.get(PLAYER).photos().getFirst();
        var rarity = store.rarityDetails(store.get(PLAYER));
        store.put(store.get(PLAYER).withNote("hello"));
        expect(store.rarityDetails(store.get(PLAYER)) == rarity, "Notes preserve the cache");
        store.put(store.get(PLAYER).seenAs("One", 200, 9));
        expect(store.rarityDetails(store.get(PLAYER)) == rarity, "Sighting counts preserve the cache");
        store.put(store.get(PLAYER).seenAs("Renamed", 201, 9));
        expect(store.rarityDetails(store.get(PLAYER)) != rarity, "Renames invalidate the cache");
        expect(photos.clear(PLAYER,true) && store.get(PLAYER)==null && Files.exists(photos.path(OTHER,file))
                && !photos.metadata(OTHER,file).subjects().contains(PLAYER),"Forgetting one subject preserves the group PNG");
        var excess=photos.path(OTHER,"333.png");
        Files.createDirectories(excess.getParent());
        try(var f=new java.io.RandomAccessFile(excess.toFile(),"rw")) { f.setLength(256L*1048576); }
        store.updateCameraPreferences(store.cameraSettings().preferences().with(CameraPreferences.Option.STORAGE_CAP,"256"));
        try { photos.add(both,101,1,false,2,image); throw new AssertionError("Storage limit bypassed"); }
        catch(PhotoStore.StorageLimitException expected) { expect(store.get(PLAYER)==null,"Failed save creates no entry"); }
        expect(photos.clear(null,true) && photos.usage()[0]==0 && store.entries().isEmpty(),"Reset clears shared and orphaned images");
        for(int version=0;version<=5;version++) {
            Path legacy=dir.resolve("phase-"+version+".json");
            Files.writeString(legacy,"{\"formatVersion\":"+version+",\"entries\":{}}");
            expect(DexStore.load(legacy).cameraSettings().preferences().get(CameraPreferences.Option.SCOPE).equals("hypixel"),"Upgrade scope is private");
        }
        Path atomic=dir.resolve("atomic.json");
        LocalJson.write(atomic,"first");
        LocalJson.write(atomic,"second");
        expect(LocalJson.read(atomic,String.class).equals("second"),"Atomic replacement is readable");
        try {
            LocalJson.replace(atomic, temporary -> {
                Files.writeString(temporary, "{ partial");
                throw new java.nio.file.FileSystemException(temporary.toString(), null, "Simulated full disk");
            });
            throw new AssertionError("A partial write was treated as success");
        } catch (java.nio.file.FileSystemException expected) { }
        expect(LocalJson.read(atomic, String.class).equals("second"), "An interrupted write preserves the previous file");
        try (var paths = Files.list(dir)) {
            expect(paths.noneMatch(candidate -> candidate.getFileName().toString().endsWith(".tmp")), "A failed write leaves no temporary file");
        }
        expect(com.playerdex.tracking.EncounterTracker.permits("hypixel",false,"MC.HYPIXEL.NET.:25565")
                && !com.playerdex.tracking.EncounterTracker.permits("hypixel",false,"hypixel.net.example.org")
                && !com.playerdex.tracking.EncounterTracker.permits("hypixel",false,null)
                && !com.playerdex.tracking.EncounterTracker.permits("all",true,"mc.hypixel.net"),"Local scope and pause gates");
    }

    private static void displayQuality() {
        expect(PhotoDisplayQuality.ORIGINAL.edge(true, 200) == Integer.MAX_VALUE
                && PhotoDisplayQuality.BALANCED.edge(true, 200) == 1080
                && PhotoDisplayQuality.PERFORMANCE.edge(true, 900) == 512
                && PhotoDisplayQuality.ORIGINAL.edge(false, 1) == 128, "Quality presets and preview minimum");
        var checker = new BufferedImage(8, 8, BufferedImage.TYPE_INT_RGB);
        for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++)
            checker.setRGB(x, y, (x + y) % 2 == 0 ? 0xFF000000 : 0xFFFFFFFF);
        int gray = PhotoPng.downscale(checker, 2).getRGB(0, 0) & 255;
        expect(gray > 100 && gray < 155, "Downscale averages details instead of stepping over alternating pixels");
        expect(com.playerdex.screen.PhotoTextures.textureBytes(3000, 3000) < com.playerdex.screen.PhotoTextures.BUDGET_BYTES
                && com.playerdex.screen.PhotoTextures.textureBytes(4000, 4000) > com.playerdex.screen.PhotoTextures.BUDGET_BYTES,
                "Budget covers the saved image limit and counts both copies");
    }

    private static void photoOutput(Path folder) throws IOException {
        Files.createDirectories(folder);
        var image = new BufferedImage(2, 2, BufferedImage.TYPE_INT_RGB);
        image.setRGB(0, 0, 0xFF112233);
        image.setRGB(0, 1, 0xFF445566);
        Path stock = folder.resolve("photo.png");
        ImageIO.write(image, "PNG", stock.toFile());

        Path first = PhotoExport.save(stock, folder, 1000);
        Path second = PhotoExport.save(stock, folder, 1000);
        expect(Files.mismatch(stock, first) == -1 && Files.mismatch(first, second) == -1 && !first.equals(second)
                && first.getParent().equals(folder.resolve(PhotoExport.DIRECTORY)),
                "PNG export keeps the original bytes and avoids overwriting a prior output");
        expect(PhotoPng.readFull(stock).getRGB(0, 0) == 0xFF112233, "Clipboard reads the full photo color");

        var bitmap = ByteBuffer.allocate(WindowsPhotoClipboard.bitmapSize(image));
        WindowsPhotoClipboard.writeBitmap(image, bitmap);
        expect(bitmap.position() == 56 && bitmap.getInt(0) == 40 && bitmap.getInt(4) == 2
                && bitmap.getInt(8) == 2 && bitmap.getShort(14) == 24, "Clipboard header contains the padded bitmap dimensions");
        expect(bitmap.get(40) == 0x66 && bitmap.get(41) == 0x55 && bitmap.get(42) == 0x44
                && bitmap.get(47) == 0 && bitmap.get(48) == 0x33 && bitmap.get(50) == 0x11,
                "Clipboard bitmap uses bottom-up BGR rows with four-byte row alignment");

        Path broken = Files.writeString(folder.resolve("broken.png"), "not a PNG");
        try {
            PhotoExport.save(broken, folder, 2000);
            throw new AssertionError("Export accepted an invalid PNG");
        } catch (IOException expected) {
            try (var outputs = Files.list(first.getParent())) {
                expect(outputs.count() == 2, "A failed export leaves no new file");
            }
        }
    }

    private static void profile(Path root) throws IOException {
        Files.createDirectories(root);
        var file = root.resolve("dex.json");
        Files.writeString(file, "{\"formatVersion\":6,\"entries\":{}}");
        DexStore dex = DexStore.load(file);
        expect(dex.profile().equals(ProfileCard.DEFAULT), "Legacy Dex loads the default card");
        String shot = "shared-aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa.png";
        dex.updateProfile(card -> card.withMotto("Local motto").withPhoto(shot).nextFrame().nextBackground());
        dex.save();
        expect(DexStore.load(file).profile().equals(dex.profile()), "Customized card persists");
        expect(new ProfileCard("x".repeat(50), "../invalid.png", "invalid", "invalid").motto().length() == 40,
                "Invalid profile fields normalize safely");

        var id = UUID.randomUUID();
        var other = UUID.randomUUID();
        var one = new DexEntry(id, "Ivy", 100, 200, 40, "unknown", List.of());
        var two = new DexEntry(other, "Paper", 120, 200, 2, "unknown", List.of());
        dex.put(one);
        dex.put(two);
        long now = System.currentTimeMillis();
        var photo = new PhotoStore.SavedPhoto(DexStore.ME, shot, new PhotoMetadata(List.of(DexStore.ME, id), id, 1,
                now - 20, false, 2));
        var log = AchievementLog.load(root.resolve("achievements.json"));
        log.unlock("first_entry", now);
        var stats = com.playerdex.collection.ProfileStats.compute(dex, List.of(photo), log, now);
        expect(stats.mostSeen().getFirst().uuid().equals(id) && stats.newest().getFirst().uuid().equals(other),
                "Profile ranks sightings and new entries independently");
        expect(stats.photosThisWeek() == 1 && stats.mostPhotographed().uuid().equals(id), "Profile uses distinct photos and their subjects");
        expect(stats.closest().stream().noneMatch(item -> item.achievement().id().equals("first_entry")), "Profile excludes earned achievements");
    }

    private static void collectionMigration(Path folder) throws IOException {
        Files.createDirectory(folder);
        Path path = folder.resolve("dex.json");
        Files.writeString(path, """
                {"formatVersion":3,"camera":{"flash":false,"maxPhotoDistance":12},"notifications":false,"entries":{"%s":{
                  "uuid":"%s","username":"  ","firstSeen":15,"lastSeen":20,"timesSeen":3,
                  "lastLocation":"unknown","photos":["100.png"]
                }}}
                """.formatted(PLAYER, PLAYER));
        var store = DexStore.load(path);
        var entry = store.get(PLAYER);
        expect(entry.photos().equals(List.of("100.png")) && entry.username().equals("Unknown player"),
                "Migration keeps photos and supplies a blank name fallback");
        expect(!entry.favorite() && entry.note().isEmpty() && !entry.shiny() && entry.capeType() == null,
                "Default Phase 3 fields when migrating Phase 2");
        expect(!store.notificationsEnabled() && !store.cameraSettings().flash()
                && store.cameraSettings().maxPhotoDistance() == 12, "Preserve Phase 2 preferences");
        var legacy = new PhotoStore(folder.resolve("photos"), store).metadata(PLAYER, "100.png");
        expect(legacy.subjects().equals(List.of(PLAYER)) && legacy.mainSubject().equals(PLAYER)
                && legacy.zoom() == 1 && legacy.timestamp() == 100, "Supply a legacy photo's metadata without moving it");
        var edited = entry.withFavorite(true).withNote("A".repeat(300)).withCape(null);
        store.put(edited.seenAs("Renamed", 24, 4).withPhotos(List.of("100.png", "200.png")));
        expect(store.save(), "Save collection fields");
        var saved = DexStore.load(path).get(PLAYER);
        expect(saved.favorite() && saved.note().length() == 200 && saved.shiny()
                && saved.photos().size() == 2 && Files.readString(path).contains("\"formatVersion\": 6"),
                "Persist and preserve collection fields across later sightings and photos");

        Path achievementPath = folder.resolve("achievements.json");
        var log = AchievementLog.load(achievementPath);
        expect(log.unlock("first_entry", 100) && !log.unlock("first_entry", 200), "Unlock once");
        log.save();
        expect(AchievementLog.load(achievementPath).unlockedAt("first_entry") == 100, "Persist original unlock time");
        Files.writeString(achievementPath, "{broken");
        expect(AchievementLog.load(achievementPath).unlockedAt("first_entry") == null, "Recover an invalid achievement file");
        try (var backups = Files.newDirectoryStream(folder, "achievements.broken-*.json")) {
            expect(backups.iterator().hasNext(), "Back up the broken achievement file");
        }
    }

    private static void legacyMigration(Path folder) throws IOException {
        Files.createDirectory(folder);
        Path path = folder.resolve("dex.json");
        Files.writeString(path, """
                {"notifications":false,"entries":{"%s":{
                  "uuid":"%s","username":"OldName","firstSeen":3,"lastSeen":8,
                  "timesSeen":4,"lastLocation":"unknown"
                }}}
                """.formatted(PLAYER, PLAYER));
        DexStore store = DexStore.load(path);
        DexEntry entry = store.get(PLAYER);
        expect(!store.notificationsEnabled(), "Preserve legacy notification preference");
        expect(entry != null && entry.photos().isEmpty(), "Default the missing legacy photos list");
        expect(entry.username().equals("OldName") && entry.timesSeen() == 4 && entry.firstSeen() == 3
                && entry.lastSeen() == 8 && entry.lastLocation().equals("unknown"), "Keep other legacy data");
        expect(store.cameraSettings().equals(CameraSettings.DEFAULT), "Supply default camera settings");
        expect(store.cameraSettings().playerDexZoom() == null && store.cameraSettings().scaleSensitivity()
                && !store.cameraSettings().thirdsGrid(), "Older books keep automatic zoom and new viewfinder defaults");
        expect(DexStore.load(path).get(PLAYER).equals(entry), "Reload the migrated entry");
        store.updateViewfinder(false, false, "minimal", true);
        expect(store.save(), "Save explicit viewfinder preferences");
        var viewfinder = DexStore.load(path).cameraSettings();
        expect(!viewfinder.zoomEnabled() && !viewfinder.scaleSensitivity() && viewfinder.thirdsGrid()
                && viewfinder.viewfinderStyle().equals("minimal")
                && viewfinder.apertureAspect() == CameraSettings.CAMERA_ASPECT, "Reload viewfinder preferences");
        Path cameraPath = folder.resolve("legacy-camera.json");
        Files.writeString(cameraPath, """
                {"formatVersion":4,"camera":{"viewfinderAspect":1.5,"viewfinderStyle":"minimal",
                  "flash":false,"thirdsGrid":true},"entries":{}}
                """);
        var migrated = DexStore.load(cameraPath).cameraSettings();
        expect(migrated.preferences().aspect() == PhotoAspect.CLASSIC && !migrated.flash()
                && migrated.thirdsGrid() && migrated.viewfinderStyle().equals("minimal")
                && migrated.preferences().minimumSubjectPercent() == 6, "Migrate Phase 4.1 camera settings");
    }

    private static void photoLimit(Path folder) throws IOException {
        Files.createDirectory(folder);
        Path path = folder.resolve("dex.json");
        Files.writeString(path, """
                {"camera":{"maxPhotosPerPlayer":2},"entries":{}}
                """);
        DexStore store = DexStore.load(path);
        PhotoStore photos = new PhotoStore(folder.resolve("photos"), store);
        var image = new BufferedImage(PhotoStore.WIDTH, PhotoStore.HEIGHT, BufferedImage.TYPE_INT_RGB);
        var third = new UUID(0, 3);
        photos.add(List.of(new PhotoStore.Subject(PLAYER, "OldName"), new PhotoStore.Subject(OTHER, "Other"),
                new PhotoStore.Subject(third, "Third")), 100, 4, true, 3, image);
        String group = store.get(PLAYER).photos().getFirst();
        expect(DexStats.from(store).photos() == 1 && DexStats.from(store).groupPhotos() == 1
                && DexStats.from(store).maxZoomPhotos() == 1, "A group photo counts once and advances both new awards");
        var renamed = List.of(new PhotoStore.Subject(PLAYER, "NewName"));
        photos.add(renamed, 101, 1, false, 1, image);
        String firstSolo = store.get(PLAYER).photos().getLast();
        photos.add(renamed, 102, 1, false, 1, image);
        DexEntry entry = store.get(PLAYER);
        String secondSolo = entry.photos().getLast();
        expect(entry.photos().equals(List.of(firstSolo, secondSolo)), "Keep the two newest links");
        expect(entry.username().equals("NewName") && entry.firstSeen() == 100, "Match renamed players by UUID");
        expect(Files.exists(photos.path(OTHER, group)), "A capped link leaves the image in other galleries");
        DexStore reloaded = DexStore.load(path);
        expect(reloaded.get(PLAYER).equals(entry) && reloaded.photoMetadata().get(group).subjects().size() == 3,
                "Reload the gallery links and original subject credits");
        expect(photos.delete(OTHER, group) && Files.exists(photos.path(third, group)), "Remove only one gallery link");
        expect(photos.delete(third, group) && !Files.exists(photos.path(third, group))
                && !store.photoMetadata().containsKey(group), "Delete the PNG and metadata after the final link");
        expect(photos.delete(PLAYER, firstSolo) && !Files.exists(photos.path(PLAYER, firstSolo)), "Remove a solo photo");
        DexStore afterDeletion = DexStore.load(path);
        expect(afterDeletion.get(PLAYER).photos().equals(List.of(secondSolo)), "Persist the deletion");
        expect(afterDeletion.lifetimePhotos() == 3, "Group shots count once and deleting photos leaves the film counter intact");

        photos.add(renamed, 103, 1, false, 3, image);
        expect(DexStats.from(store).groupPhotos() == 1, "A credit cap does not change how many players were in the frame");
        String last = store.get(PLAYER).photos().getLast();
        Files.writeString(path, Files.readString(path).replace("\"maxPhotosPerPlayer\": 2", "\"maxPhotosPerPlayer\": 1"));
        store = DexStore.load(path);
        photos = new PhotoStore(folder.resolve("photos"), store);
        photos.applyConfiguredLimit();
        expect(!Files.exists(photos.path(PLAYER, secondSolo)) && store.get(PLAYER).photos().equals(List.of(last)),
                "Prune old photos when the configured cap is lowered");
        expect(new DexEntry(PLAYER, "Name", 0, 0, 1, "unknown", List.of("../103.png", "103.png"))
                .photos().equals(List.of("103.png")), "Reject path traversal in edited photo lists");

        var me = new PhotoStore.Subject(DexStore.ME, "Me");
        photos.add(List.of(me, renamed.getFirst()), 104, 1, false, 2, PhotoAspect.PORTRAIT, image);
        var sharedSelfie = photos.latest();
        var reopened = DexStore.load(path);
        expect(reopened.entries().stream().noneMatch(saved -> saved.uuid().equals(DexStore.ME))
                && reopened.get(DexStore.ME).photos().contains(sharedSelfie.filename())
                && reopened.get(PLAYER).photos().contains(sharedSelfie.filename())
                && sharedSelfie.metadata().aspect() == PhotoAspect.PORTRAIT
                && DexStats.from(reopened).selfies() == 1 && DexStats.from(reopened).photobombs() == 1,
                "Keep Me outside the Dex while sharing photobombs, metadata, and achievement progress");
        expect(photos.deleteCapture(sharedSelfie) && store.get(DexStore.ME).photos().isEmpty()
                && store.get(PLAYER).photos().isEmpty() && !Files.exists(photos.path(DexStore.ME, sharedSelfie.filename())),
                "Playback deletion removes all gallery links and the single shared PNG");
    }

    private static void expect(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
