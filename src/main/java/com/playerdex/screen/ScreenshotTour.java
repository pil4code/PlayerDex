package com.playerdex.screen;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.playerdex.DexControls;
import com.playerdex.camera.CameraMenuScreen;
import com.playerdex.camera.PlayerCamera;
import com.playerdex.data.AchievementLog;
import com.playerdex.data.DexEntry;
import com.playerdex.data.ProfileCard;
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
import java.util.function.Function;
import java.util.function.Predicate;

/** Local, command-driven rendering review for maintainer profiles. */
public final class ScreenshotTour {
    private static final DateTimeFormatter DIRECTORY = DateTimeFormatter.ofPattern("yyyy-MM-dd_HH-mm-ss");
    private static final int SETTLE_TICKS = 9;
    private static final int FRAME_TIMEOUT = 80;
    private static final int MIN_WIDTH = 288;
    private static final int MIN_HEIGHT = 158;

    private final DexStore dex;
    private final PhotoStore photos;
    private final DexControls controls;
    private final Function<Screen, DexBookScreen> bookFactory;
    private Run run;
    private PlayerCamera camera;

    public ScreenshotTour(DexStore dex, PhotoStore photos, DexControls controls, Function<Screen, DexBookScreen> bookFactory) {
        this.dex = dex;
        this.photos = photos;
        this.controls = controls;
        this.bookFactory = bookFactory;
    }

    public boolean running() { return run != null; }
    public PlayerCamera camera() { return camera; }

    public void start(Minecraft client, boolean full) {
        if (run != null || !dex.editorMode() || client.level == null || client.player == null) return;
        var window = client.getWindow();
        int current = window.getGuiScale();
        var scales = new ArrayList<Integer>();
        if (full) {
            for (int scale = 1; scale <= 4; scale++) {
                if (window.getWidth() / scale >= MIN_WIDTH && window.getHeight() / scale >= MIN_HEIGHT) scales.add(scale);
            }
        } else {
            scales.add(current);
        }
        var steps = new ArrayList<Shot>();
        for (int scale : scales) steps.addAll(shots(scale));
        String stamp = DIRECTORY.format(LocalDateTime.now());
        Path folder = client.gameDirectory.toPath().resolve("playerdex").resolve("tour").resolve(stamp);
        // Reserve a distinct directory before capturing. The tour never replaces an earlier run.
        try {
            Files.createDirectories(folder.getParent());
            Files.createDirectory(folder);
        } catch (IOException failure) {
            LoggerFactory.getLogger("PlayerDex").warn("Could not start the local screenshot tour", failure);
            return;
        }
        run = new Run(client.gui.screen(), client.level, client.options.guiScale().get(), client.options.getCameraType(),
                client.mouseHandler.isMouseGrabbed(), client.mouseHandler.xpos(), client.mouseHandler.ypos(), folder, steps);
        if (full) for (int scale = 1; scale <= 4; scale++) {
            if (!scales.contains(scale)) run.manifest.add("- Skipped GUI " + scale + " (window too small).");
        }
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
        camera = null;
        if (current.index == current.shots.size()) { finish(client, "Complete"); return; }
        var shot = current.shots.get(current.index);
        if (client.getWindow().getGuiScale() != shot.scale || client.options.guiScale().get() != shot.scale) {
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
                || camera != null && !camera.tourFrameReady()) return;
        var shot = current.shots.get(current.index);
        String filename = String.format(Locale.ROOT, "%02d_%s_gui%d.png", current.index + 1, shot.name, shot.scale);
        current.waiting = true;
        current.pendingName = filename;
        current.pendingLine = "- " + filename + " — " + shot.check;
        current.age = 1;
        try {
            Screenshot.takeScreenshot(target, image ->
                    LocalFiles.submit(() -> {
                        try (image) {
                            if (!current.finished) image.writeToFile(current.folder.resolve(filename));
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

    public void abort(Minecraft client) { finish(client, "Aborted"); }

    private void finish(Minecraft client, String outcome) {
        var current = run;
        if (current == null) return;
        current.finished = true;
        camera = null;
        try {
            client.options.guiScale().set(current.option);
            client.options.setCameraType(current.perspective);
            client.resizeGui();
            if (client.level == current.level) {
                show(client, current.previous);
                if (current.grabbed && !client.mouseHandler.isMouseGrabbed()) client.mouseHandler.grabMouse();
                if (!current.grabbed && client.mouseHandler.isMouseGrabbed()) client.mouseHandler.releaseMouse();
                // Restore the UI pointer after screen changes. The tour never moves it to activate controls.
                if (!current.grabbed && client.isWindowActive() && (Math.abs(client.mouseHandler.xpos() - current.cursorX) > 1
                        || Math.abs(client.mouseHandler.ypos() - current.cursorY) > 1)) {
                    org.lwjgl.glfw.GLFW.glfwSetCursorPos(client.getWindow().handle(), current.cursorX, current.cursorY);
                }
            }
        } finally {
            run = null;
            LocalFiles.submit(() -> {
                if (current.pendingName != null && Files.isRegularFile(current.folder.resolve(current.pendingName))) {
                    current.manifest.add(current.pendingLine);
                }
                var report = "# PlayerDex screenshot tour\n\n" + outcome + "\n\n" + String.join("\n", current.manifest) + "\n";
                return Files.writeString(current.folder.resolve("manifest.md"), report);
            })
                    .exceptionally(failure -> {
                        LoggerFactory.getLogger("PlayerDex").warn("Could not save the tour manifest", failure);
                        return null;
                    });
        }
    }

    private List<Shot> shots(int scale) {
        var entries = dex.recentEntries();
        var tagged = find(entries, entry -> !entry.photos().isEmpty() && !dex.rarityDetails(entry).tags().isEmpty());
        var plain = find(entries, entry -> entry.photos().isEmpty() && dex.rarityDetails(entry).tags().isEmpty());
        var subject = find(entries, entry -> !entry.photos().isEmpty());
        var saved = photos.all();
        var result = new ArrayList<Shot>();
        var empty = DexStore.emptyPreview(dex.folder().resolve(".tour-preview/dex.json"));
        var emptyPhotos = new PhotoStore(empty.folder().resolve("photos"), empty);
        var emptyTracker = new EncounterTracker(empty);
        var emptyLog = AchievementLog.load(empty.folder().resolve("achievements.json"));
        var blankBook = new DexBookScreen(empty, emptyTracker, emptyPhotos, emptyLog);
        result.add(shot(scale, "welcome", "Three steps, actual bindings and Got it action",
                client -> show(client, new WelcomeScreen(null, bookFactory.apply(null), dex, controls, true))));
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
        result.add(shot(scale, "gallery_grid", "Thumbnail and caption bounds on both pages",
                client -> dex(client, null, "").openTab(BookTheme.Tab.GALLERY)));
        result.add(new Shot(scale, "gallery_viewer", "Full print, subject links and actions", "no photos", client -> {
            if (saved.isEmpty()) return false;
            var book = bookFactory.apply(null);
            var gallery = new GlobalGalleryScreen(book, dex, photos);
            show(client, new PhotoGalleryScreen(gallery, book, dex, photos, saved, saved.getFirst().key()));
            return true;
        }));
        result.add(new Shot(scale, "player_gallery", "Entry gallery and print actions", "no player has a photo", client -> {
            if (subject == null) return false;
            show(client, new PhotoGalleryScreen(bookFactory.apply(null), dex, photos, subject));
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
        for (String style : List.of("camera_body", "compact", "minimal")) for (String aspect : List.of("wide", "square", "portrait")) {
            result.add(cameraShot(scale, style + "_" + aspect, style, aspect, false, null));
        }
        result.add(cameraShot(scale, "full_body_tooltip", "camera_body", "wide", true, null));
        for (var tab : CameraMenuScreen.Page.values()) {
            result.add(cameraShot(scale, "camera_menu_" + tab.name().toLowerCase(Locale.ROOT),
                    dex.cameraSettings().viewfinderStyle(), dex.cameraSettings().preferences().get(com.playerdex.data.CameraPreferences.Option.ASPECT), false, tab));
        }
        return result;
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
        var book = bookFactory.apply(null);
        book.prepareTourShortcut(mode, hover);
        show(client, book);
        return book.tourShortcutMatches(mode);
    }

    private Shot cameraShot(int scale, String name, String style, String aspect, boolean hover, CameraMenuScreen.Page tab) {
        return new Shot(scale, name, tab == null ? "Viewfinder framing, controls, alignment and text fit"
                : "Camera body bezel, LCD header, scaled controls and space for the live viewfinder", "camera unavailable", client -> {
            // Normal camera activation requires the world view. Leave the previous Book page before entering.
            show(client, null);
            var preview = new PlayerCamera(dex, photos, controls);
            if (!preview.showForTour(client, style, aspect, hover)) return false;
            camera = preview;
            if (tab != null) show(client, CameraMenuScreen.tourPage(preview, dex, controls, tab));
            return true;
        });
    }

    private DexBookScreen dex(Minecraft client, UUID entry, String query) {
        var book = bookFactory.apply(null);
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

    private record Shot(int scale, String name, String check, String skip, Predicate<Minecraft> open) {}

    private static final class Run {
        final Screen previous;
        final ClientLevel level;
        final int option;
        final CameraType perspective;
        final boolean grabbed;
        final double cursorX, cursorY;
        final Path folder;
        final List<Shot> shots;
        final List<String> manifest = new ArrayList<>();
        Screen screen;
        int index, age;
        boolean waiting;
        String pendingName, pendingLine;
        volatile boolean finished;

        Run(Screen previous, ClientLevel level, int option, CameraType perspective, boolean grabbed, double cursorX,
            double cursorY, Path folder, List<Shot> shots) {
            this.previous = previous;
            this.level = level;
            this.option = option;
            this.perspective = perspective;
            this.grabbed = grabbed;
            this.cursorX = cursorX;
            this.cursorY = cursorY;
            this.folder = folder;
            this.shots = shots;
        }
    }
}
