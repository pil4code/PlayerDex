package com.playerdex.screen;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.playerdex.DexControls;
import com.playerdex.camera.CameraMenuScreen;
import com.playerdex.camera.PlayerCamera;
import com.playerdex.data.AchievementLog;
import com.playerdex.data.DexEntry;
import com.playerdex.data.ProfileCard;
import com.playerdex.data.TourData;
import com.playerdex.data.PhotoAspect;
import com.playerdex.data.RarityList;
import com.playerdex.tracking.EncounterTracker;
import net.minecraft.network.chat.Component;
import com.playerdex.data.DexStore;
import com.playerdex.data.LocalFiles;
import com.playerdex.data.PhotoStore;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.multiplayer.ClientLevel;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Predicate;

/** Local, command-driven rendering review for maintainer profiles. */
public final class ScreenshotTour {
    private static final DateTimeFormatter DIRECTORY = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    private static final int SETTLE_TICKS = 9;
    private static final int FRAME_TIMEOUT = 80;
    private static final int MIN_WIDTH = 288;
    private static final int MIN_HEIGHT = 158;

    public record Options(boolean full, boolean lossless, TourData.Dataset dataset) {
        public static Options parse(String arguments) {
            boolean full = false;
            boolean lossless = false;
            var dataset = TourData.Dataset.REAL;
            var seen = new java.util.HashSet<String>();
            for (String word : arguments.strip().split("\\s+")) {
                if (word.isEmpty()) continue;
                if (!seen.add(word)) throw new IllegalArgumentException(word);
                switch (word) {
                    case "full" -> full = true;
                    case "quick" -> { }
                    case "png" -> lossless = true;
                    case "stress" -> dataset = TourData.Dataset.STRESS;
                    case "empty" -> dataset = TourData.Dataset.EMPTY;
                    default -> throw new IllegalArgumentException(word);
                }
            }
            if (seen.containsAll(List.of("quick", "full")) || seen.containsAll(List.of("stress", "empty")))
                throw new IllegalArgumentException(arguments);
            return new Options(full, lossless, dataset);
        }
    }

    private final DexStore source;
    private final PhotoStore sourcePhotos;
    private final AchievementLog sourceAwards;
    private final DexControls controls;
    private TourData data;
    private Object preparing;
    private Run run;
    private PlayerCamera camera;

    public ScreenshotTour(DexStore dex, PhotoStore photos, AchievementLog awards, DexControls controls) {
        source = dex;
        sourcePhotos = photos;
        sourceAwards = awards;
        this.controls = controls;
    }

    public boolean running() { return run != null || preparing != null; }
    public PlayerCamera camera() { return camera; }

    public void start(Minecraft client, Options options) {
        if (running() || !source.editorMode() || client.level == null || client.player == null) return;
        var level = client.level;
        var request = new Object();
        preparing = request;
        LocalFiles.submit(() -> TourData.prepare(options.dataset(), source, sourcePhotos, sourceAwards))
                .whenComplete((dataset, failure) -> client.execute(() -> {
                    if (preparing != request) {
                        dispose(dataset);
                        return;
                    }
                    preparing = null;
                    if (client.level != level || client.player == null) {
                        dispose(dataset);
                        return;
                    }
                    if (failure != null) {
                        refused(client, failure);
                        return;
                    }
                    try {
                        begin(client, options, dataset);
                    } catch (IOException | RuntimeException error) {
                        data = null;
                        dispose(dataset);
                        refused(client, error);
                    }
                }));
    }

    private void begin(Minecraft client, Options options, TourData dataset) throws IOException {
        data = dataset;
        var window = client.getWindow();
        int first = options.full() ? 1 : 2;
        int last = options.full() ? 4 : 3;
        var steps = new ArrayList<Shot>();
        var skipped = new ArrayList<String>();
        for (int scale = first; scale <= last; scale++) {
            if (window.getWidth() / scale >= MIN_WIDTH && window.getHeight() / scale >= MIN_HEIGHT) steps.addAll(shots(scale));
            else skipped.add("- Skipped GUI " + scale + " (window too small).");
        }
        if (steps.isEmpty()) throw new IOException("The window is too small for the chosen scales");
        var originalWindow = new WindowSize(window.getScreenWidth(), window.getScreenHeight());
        String scales = steps.stream().map(Shot::scale).distinct().map(String::valueOf)
                .collect(java.util.stream.Collectors.joining(", "));
        String version = net.fabricmc.loader.api.FabricLoader.getInstance().getModContainer("playerdex")
                .orElseThrow().getMetadata().getVersion().getFriendlyString();
        String dimensions = "Minecraft " + net.minecraft.SharedConstants.getCurrentVersion().name() + " · PlayerDex " + version
                + "\n\nWindow " + originalWindow.label() + " · Framebuffer " + window.getWidth() + " × " + window.getHeight()
                + " · Requested GUI scales " + scales;
        if (options.full() && options.dataset() == TourData.Dataset.REAL) {
            if (com.playerdex.compat.GameCompat.isFullscreen(window)) {
                skipped.add("- Skipped window-size comparison in fullscreen.");
            } else {
                for (var size : List.of(new WindowSize(1280, 720), new WindowSize(1920, 1080))) {
                    for (int scale : List.of(2, 3)) {
                        steps.add(new Shot(scale, "camera_auto_" + size.width + "x" + size.height,
                                "Book and Auto camera shortcut stay clear of the tabs and ribbons",
                                "GUI scale unavailable", clientForShot -> shortcut(clientForShot, "auto", false), size));
                    }
                }
            }
        }
        var stamp = DIRECTORY.format(LocalDateTime.now()) + "-" + options.dataset().name().toLowerCase(Locale.ROOT);
        var parent = client.gameDirectory.toPath().resolve("playerdex/tour");
        Files.createDirectories(parent);
        Path folder = Files.createTempDirectory(parent, stamp + "-");
        run = new Run(client.gui.screen(), client.level, client.options.guiScale().get(), client.options.getCameraType(),
                client.mouseHandler.isMouseGrabbed(), folder, steps, options, originalWindow, dimensions, new TourFontAudit(client.font));
        run.manifest.addAll(skipped);
    }

    private static void refused(Minecraft client, Throwable failure) {
        LoggerFactory.getLogger("PlayerDex").warn("Could not prepare an independent screenshot tour", failure);
        client.gui.hud.getChat().addClientSystemMessage(Component.translatable("playerdex.tour.prepare_failed"));
    }

    private static void dispose(TourData dataset) {
        if (dataset != null) LocalFiles.submit(() -> { dataset.close(); return null; })
                .exceptionally(failure -> {
                    LoggerFactory.getLogger("PlayerDex").warn("Could not remove temporary tour files", failure);
                    return null;
                });
    }

    public void tick(Minecraft client) {
        var current = run;
        if (current == null) return;
        try {
            if (client.level != current.level || client.player == null) { finish(client, "World changed"); return; }
            if (current.waiting) {
                if (++current.age > FRAME_TIMEOUT) finish(client, "Screenshot readback timed out");
                return;
            }
            if (current.age == 0) beginNext(client, current);
            else if (++current.age > FRAME_TIMEOUT) {
                current.manifest.add("- Skipped " + current.shots.get(current.index).name + " (no rendered frame).");
                current.index++;
                current.age = 0;
            }
        } catch (RuntimeException failure) {
            LoggerFactory.getLogger("PlayerDex").warn("Local screenshot tour failed", failure);
            finish(client, "Stopped after an error");
        }
    }

    private void beginNext(Minecraft client, Run current) {
        clearPreview(client);
        if (current.index == current.shots.size()) { finish(client, "Complete"); return; }
        var shot = current.shots.get(current.index);
        var window = client.getWindow();
        if (shot.window != null && !shot.window.equals(current.resizedTo)) {
            current.resizedTo = shot.window;
            window.setWindowed(shot.window.width, shot.window.height);
            return;
        }
        if (shot.window != null && (window.getScreenWidth() != shot.window.width || window.getScreenHeight() != shot.window.height)) {
            if (++current.resizeTicks < 20) return;
            current.resizeTicks = 0;
            current.manifest.add("- Skipped " + shot.name + " at GUI " + shot.scale + " (window size unavailable).");
            current.index++;
            return;
        }
        current.resizeTicks = 0;
        if (window.getGuiScale() != shot.scale || client.options.guiScale().get() != shot.scale) {
            client.options.guiScale().set(shot.scale);
            client.resizeGui();
        }
        if (!shot.open.test(client)) {
            current.manifest.add("- Skipped " + shot.name + " at GUI " + shot.scale + " (" + shot.skip + ").");
            current.index++;
            return;
        }
        current.screen = client.gui.screen();
        current.age = 1;
    }

    public void rendered(Minecraft client, RenderTarget target) {
        var current = run;
        if (current == null || current.age < SETTLE_TICKS || current.waiting || client.gui.screen() != current.screen
                || camera != null && !camera.tourFrameReady()
                || current.screen instanceof ShareCardScreen card && !card.ready()) return;
        var shot = current.shots.get(current.index);
        String filename = String.format(Locale.ROOT, "%03d_%s_gui%d.%s", current.index + 1, shot.name, shot.scale,
                current.options.lossless() ? "png" : "jpg");
        current.waiting = true;
        current.pendingName = filename;
        var window = client.getWindow();
        current.pendingLine = "- " + filename + " — " + shot.check + " (" + window.getWidth() + " × "
                + window.getHeight() + ", GUI " + window.getGuiScale() + ")";
        current.age = 1;
        try {
            Screenshot.takeScreenshot(target, image ->
                    LocalFiles.submit(() -> {
                        try (image) {
                            if (!current.finished) TourImages.write(image, current.folder.resolve(filename), current.options.lossless());
                        }
                        return null;
                    }).whenComplete((unused, error) -> client.execute(() -> {
                        if (run != current) return;
                        if (error != null) {
                            LoggerFactory.getLogger("PlayerDex").warn("Could not save a tour screenshot", error);
                            finish(client, "Stopped after a write error");
                            return;
                        }
                        current.manifest.add(current.pendingLine);
                        current.pendingName = current.pendingLine = null;
                        current.waiting = false;
                        current.age = 0;
                        current.index++;
                    })));
        } catch (RuntimeException failure) {
            LoggerFactory.getLogger("PlayerDex").warn("Could not read a tour screenshot", failure);
            finish(client, "Stopped after a framebuffer error");
        }
    }

    public void abort(Minecraft client) {
        preparing = null;
        finish(client, "Aborted");
    }

    private void clearPreview(Minecraft client) {
        if (camera != null) camera.close(client);
        camera = null;
        if (run != null) {
            run.pointer = null;
            run.toast = null;
            run.pressed = null;
        }
    }

    private void finish(Minecraft client, String outcome) {
        var current = run;
        if (current == null) return;
        current.finished = true;
        current.glyphReport = current.fontAudit.report();
        clearPreview(client);
        var dataset = data;
        data = null;
        try {
            if (current.resizedTo != null) {
                client.getWindow().setWindowed(current.originalWindow.width, current.originalWindow.height);
            }
            client.options.guiScale().set(current.option);
            client.options.setCameraType(current.perspective);
            client.resizeGui();
            if (client.level == current.level) {
                show(client, current.previous);
                if (current.grabbed && !client.mouseHandler.isMouseGrabbed()) client.mouseHandler.grabMouse();
                if (!current.grabbed && client.mouseHandler.isMouseGrabbed()) client.mouseHandler.releaseMouse();
            }
        } finally {
            run = null;
            dispose(dataset);
            LocalFiles.submit(() -> {
                if (current.pendingName != null && Files.isRegularFile(current.folder.resolve(current.pendingName))) {
                    current.manifest.add(current.pendingLine);
                }
                var report = "# PlayerDex screenshot tour\n\n" + outcome + "\n\n" + current.options.dataset() + "\n\n"
                        + current.dimensions + "\n\n" + current.glyphReport + "\n\n" + String.join("\n", current.manifest) + "\n";
                return Files.writeString(current.folder.resolve("manifest.md"), report);
            })
                    .exceptionally(failure -> {
                        LoggerFactory.getLogger("PlayerDex").warn("Could not save the tour manifest", failure);
                        return null;
                    });
        }
    }

    void auditText(net.minecraft.client.gui.Font font, String text) {
        if (run != null) run.fontAudit.check(font, text);
    }

    public int pointerX(int fallback) { return run == null || run.pointer == null ? fallback : run.pointer.midX(); }
    public int pointerY(int fallback) { return run == null || run.pointer == null ? fallback : run.pointer.y() + run.pointer.height() / 2; }
    public boolean previewPress(net.minecraft.client.gui.components.AbstractWidget widget) { return run != null && run.pressed == widget; }

    public void decorate(Minecraft client, net.minecraft.client.renderer.state.gui.GuiRenderState gui) {
        if (run == null || run.toast == null) return;
        var g = new net.minecraft.client.gui.GuiGraphicsExtractor(client, gui, -1, -1);
        g.pose().pushMatrix().translate(g.guiWidth() - run.toast.width() - 4, 4);
        run.toast.extractRenderState(g, client.font, 800);
        g.pose().popMatrix();
    }

    private List<Shot> shots(int scale) {
        var dex = data.dex;
        var photos = data.photos;
        var entries = dex.recentEntries();
        var tagged = find(entries, entry -> !entry.photos().isEmpty() && !dex.rarityDetails(entry).tags().isEmpty());
        var plain = find(entries, entry -> entry.photos().isEmpty() && dex.rarityDetails(entry).tags().isEmpty());
        var subject = find(entries, entry -> !entry.photos().isEmpty());
        var saved = photos.all().stream()
                .sorted(java.util.Comparator.comparingLong((PhotoStore.SavedPhoto shot) -> shot.metadata().timestamp()).reversed())
                .toList();
        var result = new ArrayList<Shot>();
        var empty = dex.emptyPreview(dex.folder().resolve("empty-preview/dex.json"));
        var emptyPhotos = new PhotoStore(empty.folder().resolve("photos"), empty);
        var emptyTracker = new EncounterTracker(empty);
        var emptyLog = AchievementLog.load(empty.folder().resolve("achievements.json"));
        var blankBook = new DexBookScreen(empty, emptyTracker, emptyPhotos, emptyLog);
        result.add(shot(scale, "welcome", "Three steps, actual bindings and Got it action",
                client -> show(client, new WelcomeScreen(null, book(), dex, controls, true))));
        result.add(shot(scale, "dex_empty", "Empty advice centered in detail page; entry controls hidden",
                client -> show(client, blankBook)));
        result.add(shot(scale, "gallery_empty", "First-photo prompt stays clear of the ribbons",
                client -> show(client, new GlobalGalleryScreen(blankBook, empty, emptyPhotos))));
        result.add(shot(scale, "dex_default", "Default book and spine spacing", client -> dex(client, null, "")));
        result.add(shot(scale, "dex_ribbons_active", "Favorites and Rarity, modal panel and clear counter", client -> {
            dex(client, null, "").showTourRibbons();
        }));
        result.add(new Shot(scale, "dex_entry_with_tags_and_photo", "Tag chips, photo, text fit and margins",
                "no entry has both tags and a photo", client -> entry(client, tagged)));
        result.add(new Shot(scale, "dex_entry_plain_no_photo", "Plain entry and empty photo slot",
                "no plain entry without a photo", client -> entry(client, plain)));
        result.add(shot(scale, "dex_no_matches", "Empty search and navigation", client -> dex(client, null, "!")));
        result.add(new Shot(scale, "dex_high_contrast", "Readable rarity shapes and tag text in high contrast", "no entry", client -> {
            if (entries.isEmpty()) return false;
            var book = book();
            book.prepareTourContrast();
            book.prepareTour(tagged == null ? entries.getFirst().uuid() : tagged, "");
            show(client, book);
            return true;
        }));
        result.add(shot(scale, "gallery_grid", "Thumbnail and caption bounds on both pages",
                client -> dex(client, null, "").openTab(BookTheme.Tab.GALLERY)));
        result.add(new Shot(scale, "gallery_viewer", "Full print, subject links and actions", "no photos", client -> {
            if (saved.isEmpty()) return false;
            var book = book();
            var gallery = new GlobalGalleryScreen(book, dex, photos);
            show(client, new PhotoGalleryScreen(gallery, book, dex, photos, saved, saved.getFirst().key()));
            return true;
        }));
        result.add(new Shot(scale, "player_gallery", "Entry gallery and print actions", "no player has a photo", client -> {
            if (subject == null) return false;
            show(client, new PhotoGalleryScreen(book(), dex, photos, subject));
            return true;
        }));
        result.add(shot(scale, "profile_default", "Personal card, distribution bars and spine spacing",
                client -> dex(client, null, "").openTab(BookTheme.Tab.PROFILE)));
        result.add(shot(scale, "profile_photo_picker", "Personal photos, selfies first, light paper and full tooltips", client -> {
            var profile = profile(client);
            show(client, new ProfilePhotoScreen(profile, dex, photos,
                    ProfilePhotoScreen.personal(saved, client.player.getUUID())));
        }));
        result.add(shot(scale, "profile_customized", "Custom frame, backdrop and motto; featured print when available", client -> {
            var personal = ProfilePhotoScreen.personal(saved, client.player.getUUID());
            var profile = profile(client);
            profile.tourCustomization(new ProfileCard(Component.translatable("playerdex.tour.motto").getString(),
                    personal.isEmpty() ? null : personal.getFirst().key(), "brass", "sage"));
            show(client, profile);
            profile.refreshTourCard();
        }));
        result.add(shot(scale, "editor_players", "Player names, faces, tags and lookup controls", client -> {
            var book = dex(client, null, "");
            book.openTab(BookTheme.Tab.EDITOR);
        }));
        result.add(shot(scale, "editor_looked_up", "Preview of a fake looked-up card; UUID available through Copy only", client -> {
            var editor = editor(client);
            editor.tourResult(new RarityList.Profile(UUID.fromString("a41103b4-f765-4553-901e-b99515ca602d"), "SampleLens", 0));
            editor.refreshTourMode();
        }));
        result.add(shot(scale, "editor_tags", "Tag manager, ordering and color controls", client -> {
            var editor = editor(client);
            editor.tourTags();
            editor.refreshTourMode();
        }));
        result.add(shot(scale, "achievements_default", "Achievement layout and counter",
                client -> dex(client, null, "").openTab(BookTheme.Tab.AWARDS)));
        result.add(new Shot(scale, "achievements_filtered", "Earned ribbon and filtered patches", "no Earned ribbon",
                client -> showEarned(client)));
        result.add(shot(scale, "settings_top", "Settings header, controls and display options",
                client -> dex(client, null, "").openTab(BookTheme.Tab.SETTINGS)));
        result.add(shot(scale, "settings_bottom", "Scrolled settings and footer", client -> {
            dex(client, null, "").openTab(BookTheme.Tab.SETTINGS);
            ((DexSettingsScreen) client.gui.screen()).showTourBottom();
        }));
        result.add(new Shot(scale, "camera_pocket", "Pocket and tabs separation", "pocket does not fit",
                client -> shortcut(client, "pocket", false)));
        result.add(new Shot(scale, "camera_pocket_hover", "Raised pocket camera and tooltip", "pocket does not fit",
                client -> shortcut(client, "pocket", true)));
        result.add(new Shot(scale, "camera_mini", "Mini camera, cord and cover anchor", "mini does not fit",
                client -> shortcut(client, "mini", false)));
        result.add(new Shot(scale, "camera_mini_hover", "Actual key on the drawn keycap inside the Mini tooltip", "mini does not fit",
                client -> shortcut(client, "mini", true)));
        for (String style : List.of("camera_body", "compact", "minimal")) for (String aspect : List.of("wide", "square", "portrait")) {
            result.add(cameraShot(scale, style + "_" + aspect, style, aspect, false, null));
        }
        result.add(cameraShot(scale, "full_body_tooltip", "camera_body", "wide", true, null));
        for (var tab : CameraMenuScreen.Page.values()) {
            result.add(cameraShot(scale, "camera_menu_" + tab.name().toLowerCase(Locale.ROOT),
                    dex.cameraSettings().viewfinderStyle(), dex.cameraSettings().preferences().get(com.playerdex.data.CameraPreferences.Option.ASPECT), false, tab));
        }
        for (String ribbon : List.of("favorite", "photo", "note", "rarity", "tags", "length", "recent")) {
            result.add(shot(scale, "dex_ribbon_" + ribbon, "Ribbon highlight, panel or toggle, and spine clearance",
                    client -> dex(client, null, "").showTourRibbon(ribbon)));
        }
        for (String ribbon : List.of("selfies", "group", "aspect", "zoomed", "recent")) {
            result.add(shot(scale, "gallery_ribbon_" + ribbon, "Ribbon highlight, available choices and empty results", client -> {
                dex(client, null, "").openTab(BookTheme.Tab.GALLERY);
                ((GlobalGalleryScreen) client.gui.screen()).showTourRibbon(ribbon);
            }));
        }
        for (String ribbon : List.of("earned", "locked", "category", "earned_recent")) {
            result.add(shot(scale, "achievements_ribbon_" + ribbon, "Filter state, patch spacing and choice panel", client -> {
                dex(client, null, "").openTab(BookTheme.Tab.AWARDS);
                ((AchievementScreen) client.gui.screen()).showTourRibbon(ribbon);
            }));
        }
        for (boolean earned : List.of(true, false)) {
            result.add(new Shot(scale, "achievement_tooltip_" + (earned ? "earned" : "locked"),
                    "Popup stays in the window; earned date or locked requirement is fully readable", "no matching patch", client -> {
                var book = dex(client, null, "");
                var screen = new AchievementScreen(book, data.dex, earned ? data.awards : data.lockedAwards());
                show(client, screen);
                run.pointer = screen.tourPatch(earned);
                return run.pointer != null;
            }));
        }
        result.add(shot(scale, "settings_privacy", "Privacy section, lookup controls, and spacing above the footer", client -> {
            dex(client, null, "").openTab(BookTheme.Tab.SETTINGS);
            ((DexSettingsScreen) client.gui.screen()).showTourPrivacy();
        }));
        result.add(shot(scale, "data_privacy", "Controls, storage usage and complete privacy wording", client ->
                show(client, new DataScreen(book(), data.dex))));
        result.add(shot(scale, "confirm_delete_all_photos", "Title, scope and safe Cancel action", client ->
                DataScreen.confirm(client, book(), data.dex, data.photos, null, false)));
        result.add(shot(scale, "confirm_reset_dex", "Warning and safe Cancel action are fully visible", client ->
                DataScreen.confirm(client, book(), data.dex, data.photos, null, true)));
        result.add(new Shot(scale, "confirm_delete_entry", "Entry warning fits; separate Cancel action", "no entry", client -> {
            if (entries.isEmpty()) return false;
            DataScreen.confirm(client, book(), data.dex, data.photos, entries.getFirst().uuid(), true);
            return true;
        }));
        result.add(new Shot(scale, "confirm_delete_photo", "Capture-wide delete warning and Cancel action", "no photos", client -> {
            if (saved.isEmpty()) return false;
            var view = viewer(client, saved, saved.getFirst());
            view.confirmDelete();
            return true;
        }));
        result.add(new Shot(scale, "share_card_entry", "Card preview, photo, text fit and action row", "no photo", client -> {
            if (subject == null) return false;
            show(client, book().shareCard(dex.get(subject)));
            return true;
        }));
        result.add(shot(scale, "share_card_profile", "Own card with frame, backdrop and totals", client -> show(client, profile(client).shareCard())));
        result.add(shot(scale, "backup", "Backup list, explanation and folder button", client -> show(client, new BackupScreen(book(),
                new com.playerdex.data.DexBackup(dex, photos, data.awards, dex.folder())))));
        for (var aspect : PhotoAspect.values()) {
            result.add(new Shot(scale, "viewer_" + aspect.name().toLowerCase(Locale.ROOT),
                    "Frame geometry, action labels, exact date and readable subject links", "no photo of this aspect", client -> {
                var photo = saved.stream().filter(item -> item.metadata().aspect() == aspect).findFirst();
                if (photo.isEmpty()) return false;
                viewer(client, saved, photo.get());
                return true;
            }));
        }
        for (boolean pressed : List.of(false, true)) {
            result.add(new Shot(scale, "button_" + (pressed ? "pressed" : "hover"), "Button contrast and pressed or hover treatment",
                    "page button unavailable", client -> buttonPreview(client, pressed)));
        }
        result.add(shot(scale, "toast_new_entry", "Entry toast text fits without rarity or tag information", client ->
                toast(client, Component.translatable("playerdex.settings.new_entry"), Component.literal("SampleLens"), null)));
        result.add(shot(scale, "toast_achievement", "Achievement toast title and second line", client ->
                toast(client, Component.translatable("playerdex.achievement.toast"), Component.translatable(
                        com.playerdex.collection.Achievement.DEFINITIONS.getFirst().nameKey()),
                        com.playerdex.collection.Achievement.DEFINITIONS.getFirst())));
        result.add(new Shot(scale, "mod_menu_config", "Standalone configure screen and Book button", "Mod Menu unavailable", client -> {
            if (!net.fabricmc.loader.api.FabricLoader.getInstance().isModLoaded("modmenu")) return false;
            show(client, new DexSettingsScreen(new net.minecraft.client.gui.screens.TitleScreen(), data.dex, controls, parent -> book()));
            return true;
        }));
        result.add(cameraShot(scale, "camera_grid", "camera_body", "wide", false, null, 1));
        result.add(cameraShot(scale, "camera_selfie", "camera_body", "wide", false, null, 2));
        result.add(cameraShot(scale, "camera_shutter_mid", "camera_body", "wide", false, null, 3));
        result.add(cameraShot(scale, "camera_playback", "camera_body", "wide", false, null, 4));
        result.add(cameraShot(scale, "camera_develop_mid", "compact", "wide", false, null, 5));
        for (var style : List.of("camera_body", "compact", "minimal")) {
            for (var aspect : List.of("classic", "standard")) result.add(cameraShot(scale, style + "_" + aspect, style, aspect, false, null));
        }
        return result;
    }

    private PhotoGalleryScreen viewer(Minecraft client, List<PhotoStore.SavedPhoto> shots, PhotoStore.SavedPhoto selected) {
        var book = book();
        var gallery = new GlobalGalleryScreen(book, data.dex, data.photos);
        var view = new PhotoGalleryScreen(gallery, book, data.dex, data.photos, shots, selected.key());
        show(client, view);
        return view;
    }

    private void toast(Minecraft client, Component title, Component caption, com.playerdex.collection.Achievement award) {
        dex(client, null, "");
        // Extract a standalone toast so the player's live queue and sounds remain untouched.
        run.toast = new BookToast(title, caption, award);
        if (award == null) run.toast.player = new UUID(0, 1);
    }

    private boolean buttonPreview(Minecraft client, boolean pressed) {
        var screen = dex(client, null, "");
        for (var item : screen.children()) if (item instanceof net.minecraft.client.gui.components.Button button
                && button.visible && button.active
                && button.getMessage().getString().equals(com.playerdex.UiText.get("playerdex.ui.recently_seen"))) {
            run.pointer = new BookLayout.Rect(button.getX(), button.getY(), button.getWidth(), button.getHeight());
            if (pressed) run.pressed = button;
            return true;
        }
        return false;
    }

    private ProfileScreen profile(Minecraft client) {
        dex(client, null, "").openTab(BookTheme.Tab.PROFILE);
        return (ProfileScreen) client.gui.screen();
    }

    private EditorScreen editor(Minecraft client) {
        dex(client, null, "").openTab(BookTheme.Tab.EDITOR);
        return (EditorScreen) client.gui.screen();
    }

    private boolean showEarned(Minecraft client) {
        dex(client, null, "").openTab(BookTheme.Tab.AWARDS);
        ((AchievementScreen) client.gui.screen()).showEarnedForTour();
        return true;
    }

    private boolean shortcut(Minecraft client, String mode, boolean hover) {
        var book = book();
        book.prepareTourShortcut(mode, hover);
        if (mode.equals("auto")) run.pointer = new BookLayout.Rect(0, 0, 1, 1);
        show(client, book);
        return book.tourShortcutMatches(mode);
    }

    private Shot cameraShot(int scale, String name, String style, String aspect, boolean hover, CameraMenuScreen.Page tab) {
        return cameraShot(scale, name, style, aspect, hover, tab, 0);
    }

    private Shot cameraShot(int scale, String name, String style, String aspect, boolean hover, CameraMenuScreen.Page tab, int variant) {
        return new Shot(scale, name, tab == null ? "Viewfinder framing, controls, alignment and text fit"
                : "Camera body bezel, LCD header, scaled controls and space for the live viewfinder",
                variant >= 4 ? "no readable local photo or camera unavailable" : "camera unavailable", client -> {
            // Normal camera activation requires the world view. Leave the previous Book page before entering.
            show(client, null);
            var preview = new PlayerCamera(data.dex, data.photos, controls);
            if (!preview.showForTour(client, style, aspect, hover, variant == 1, variant == 2, variant == 3, variant == 4, variant == 5)) {
                preview.close(client);
                return false;
            }
            camera = preview;
            if (tab != null) show(client, CameraMenuScreen.tourPage(preview, data.dex, controls, tab));
            return true;
        });
    }

    private DexBookScreen book() {
        return new DexBookScreen(data.dex, data.tracker, data.photos, data.awards);
    }

    private DexBookScreen dex(Minecraft client, UUID entry, String query) {
        var book = book();
        book.prepareTour(entry, query);
        show(client, book);
        return book;
    }

    private boolean entry(Minecraft client, UUID entry) {
        if (entry == null) return false;
        dex(client, entry, "");
        return true;
    }

    private static UUID find(List<DexEntry> entries, Predicate<DexEntry> filter) {
        return entries.stream().filter(filter).findFirst().map(DexEntry::uuid).orElse(null);
    }

    private static Shot shot(int scale, String name, String check, java.util.function.Consumer<Minecraft> open) {
        return new Shot(scale, name, check, "unavailable", client -> { open.accept(client); return true; });
    }

    private static void show(Minecraft client, Screen screen) {
        if (screen == null) client.gui.setScreen(null);
        else client.setScreenAndShow(screen);
    }

    private record WindowSize(int width, int height) {
        String label() { return width + " × " + height; }
    }

    private record Shot(int scale, String name, String check, String skip, Predicate<Minecraft> open, WindowSize window) {
        Shot(int scale, String name, String check, String skip, Predicate<Minecraft> open) {
            this(scale, name, check, skip, open, null);
        }
    }

    private static final class Run {
        final Screen previous;
        final ClientLevel level;
        final int option;
        final CameraType perspective;
        final boolean grabbed;
        final Path folder;
        final List<Shot> shots;
        final Options options;
        final WindowSize originalWindow;
        final String dimensions;
        final TourFontAudit fontAudit;
        String glyphReport;
        WindowSize resizedTo;
        int resizeTicks;
        BookLayout.Rect pointer;
        net.minecraft.client.gui.components.AbstractWidget pressed;
        BookToast toast;
        final List<String> manifest = new ArrayList<>();
        Screen screen;
        int index, age;
        boolean waiting;
        String pendingName, pendingLine;
        volatile boolean finished;

        Run(Screen previous, ClientLevel level, int option, CameraType perspective, boolean grabbed,
            Path folder, List<Shot> shots, Options options, WindowSize originalWindow, String dimensions, TourFontAudit fontAudit) {
            this.previous = previous;
            this.level = level;
            this.option = option;
            this.perspective = perspective;
            this.grabbed = grabbed;
            this.folder = folder;
            this.shots = shots;
            this.options = options;
            this.originalWindow = originalWindow;
            this.dimensions = dimensions;
            this.fontAudit = fontAudit;
        }
    }
}
