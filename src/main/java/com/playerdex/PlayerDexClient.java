package com.playerdex;

import com.playerdex.camera.PlayerCamera;
import net.minecraft.network.chat.Component;
import com.playerdex.collection.AchievementTracker;
import com.playerdex.data.AchievementLog;
import com.playerdex.data.DexStore;
import com.playerdex.data.PhotoStore;
import com.playerdex.screen.BookToast;
import com.playerdex.screen.DexBookScreen;
import com.playerdex.screen.DexSettingsScreen;
import com.playerdex.tracking.EncounterTracker;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.Minecraft;

import java.time.Duration;

public final class PlayerDexClient implements ClientModInitializer {
    private static final long SAVE_INTERVAL = Duration.ofSeconds(30).toNanos();
    private static final long TOAST_GROUP = Duration.ofSeconds(5).toNanos();
    private static long lastToast;
    private static int toastCount;
    private static final java.util.List<Newcomer> hiddenToasts = new java.util.ArrayList<>();
    private static final java.util.Map<java.util.UUID, Long> announced = new java.util.HashMap<>();

    private record Newcomer(java.util.UUID id, String name) {}

    /** Tracking can record someone while their photo is still being saved. Only announce them once. */
    public static void newEntryToast(Minecraft client, java.util.UUID id, String username) {
        long now = System.nanoTime();
        announced.values().removeIf(time -> now - time > Duration.ofSeconds(10).toNanos());
        if (announced.putIfAbsent(id, now) == null) newEntryToast(client, new Newcomer(id, username));
    }

    /** Players met within a few seconds share one toast. A second toast would replace the first. */
    private static void newEntryToast(Minecraft client, Newcomer player) {
        // Toasts are invisible behind the raised camera. Show them once it is lowered.
        if (instance != null && instance.camera.active(client)) {
            hiddenToasts.add(player);
            return;
        }
        long now = System.nanoTime();
        toastCount = toastCount > 0 && now - lastToast < TOAST_GROUP ? toastCount + 1 : 1;
        lastToast = now;
        com.playerdex.screen.BookToast.newEntry(client, player.id(), toastCount == 1 ? Component.literal(player.name())
                        : Component.translatable("playerdex.settings.new_entry_more", player.name(), UiText.number(toastCount - 1)));
    }

    private void showHiddenToasts(Minecraft client) {
        if (hiddenToasts.isEmpty() || client.player == null || camera.active(client)) return;
        var names = java.util.List.copyOf(hiddenToasts);
        hiddenToasts.clear();
        names.forEach(player -> newEntryToast(client, player));
    }

    /** The welcome pages explain the keys, but only someone who knows the Book key ever sees them. */
    private void introduce(Minecraft client) {
        if (introduced || client.player == null || client.gui.screen() != null || camera.active(client) || ++introTicks < 100) return;
        introduced = true;
        if (store.cameraSettings().preferences().enabled(com.playerdex.data.CameraPreferences.Option.WELCOME_SEEN)) return;
        client.gui.hud.getChat().addClientSystemMessage(controls.book().isUnbound() ? Component.translatable("playerdex.intro.command")
                : Component.translatable("playerdex.intro.key", com.playerdex.screen.Keycaps.name(controls.book())));
    }

    private void explainLoadProblem(Minecraft client) {
        if (loadExplained || client.player == null) return;
        loadExplained = true;
        String key = switch (store.loadStatus()) {
            case OK -> null;
            case REPAIRED -> "playerdex.load.repaired";
            case RESET -> "playerdex.load.reset";
            case NEWER -> "playerdex.load.newer";
        };
        if (key != null) client.gui.hud.getChat().addClientSystemMessage(
                Component.translatable(key, store.backupName() == null ? "dex.json" : store.backupName()));
    }

    private static PlayerDexClient instance;

    private PlayerCamera camera;
    private DexControls controls;
    private DexStore store;
    private EncounterTracker tracker;
    private com.playerdex.skin.SkinFetchQueue skinFetch;
    private PhotoStore photos;
    private AchievementLog achievementLog;
    private boolean openFromCommand;
    private boolean loadExplained;
    private boolean introduced;
    private boolean bookKeyReady = true;
    private final KeyPresses keyPresses = new KeyPresses();
    private int introTicks;
    private com.playerdex.screen.ScreenshotTour tour;
    private com.playerdex.screen.ScreenshotTour.Options requestedTour;
    private long lastSave = System.nanoTime();
    private long idleSince;

    @Override
    public void onInitializeClient() {
        var root = FabricLoader.getInstance().getConfigDir().resolve("playerdex");
        store = DexStore.load(root.resolve("dex.json"));
        achievementLog = AchievementLog.load(root.resolve("achievements.json"));
        var achievements = new AchievementTracker(store, achievementLog);
        if (store.editorMode()) com.playerdex.data.LocalFiles.submit(() -> {
            try { store.rarityList().reload(); }
            catch (java.io.IOException failure) {
                org.slf4j.LoggerFactory.getLogger("PlayerDex").warn("Could not read the rarity list", failure);
            }
            return null;
        });
        tracker = new EncounterTracker(store);
        skinFetch = new com.playerdex.skin.SkinFetchQueue(store, tracker.skinDisk());
        photos = new PhotoStore(root.resolve("photos"), store);
        com.playerdex.data.LocalFiles.submit(() -> { synchronized (store) { photos.applyConfiguredLimit(); } return null; });
        controls = DexControls.register();
        camera = new PlayerCamera(store, photos, controls);
        instance = this;
        if (store.editorMode()) {
            tour = new com.playerdex.screen.ScreenshotTour(store, photos, achievementLog, controls);
            ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                    dispatcher.register(ClientCommands.literal("playerdex_tour")
                            .executes(context -> requestTour(context.getSource().getClient(), ""))
                            .then(ClientCommands.argument("options", com.mojang.brigadier.arguments.StringArgumentType.greedyString())
                                    .executes(context -> requestTour(context.getSource().getClient(),
                                            com.mojang.brigadier.arguments.StringArgumentType.getString(context, "options"))))));
        }
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            camera.close(client);
        });
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            if (tour != null) tour.abort(client);
            camera.close(client);
            idleSince = 0;
            hiddenToasts.clear();
            toastCount = 0;
        });
        var openBook = controls.book();
        ScreenEvents.BEFORE_INIT.register((client, screen, width, height) -> {
            if ((tour == null || !tour.running()) && !(screen instanceof com.playerdex.camera.CameraMenuScreen)) {
                camera.exit();
            }
        });

        ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                dispatcher.register(ClientCommands.literal("playerdex").executes(context -> {
                    // Chat closes itself after dispatching. Open the book on the next client tick.
                    openFromCommand = true;
                    return 1;
                })));

        ClientTickEvents.START_CLIENT_TICK.register(client -> {
            if (requestedTour != null && !(client.gui.screen() instanceof ChatScreen)) {
                var options = requestedTour;
                requestedTour = null;
                tour.start(client, options);
            }
            if (tour != null && tour.running()) return;
            if (keyPresses.fresh(controls.pause())) {
                store.cycleCameraOption(com.playerdex.data.CameraPreferences.Option.PAUSED);
                client.gui.hud.setOverlayMessage(Component.translatable(store.cameraSettings().preferences().enabled(
                        com.playerdex.data.CameraPreferences.Option.PAUSED) ? "playerdex.pause.on" : "playerdex.pause.off"), false);
            }
            if (camera.active(client)) {
                // The vanilla setting beneath the temporary view stays intact.
                // A Selfie shortcut on the same key already does this.
                var selfie = controls.actions().get(com.playerdex.camera.CameraAction.SELFIE);
                if (keyPresses.fresh(client.options.keyTogglePerspective)
                        && (selfie == null || !selfie.same(client.options.keyTogglePerspective))) camera.toggleSelfie(client);
            }
            if (openFromCommand && !(client.gui.screen() instanceof ChatScreen)) {
                openFromCommand = false;
                if (client.player != null) {
                    client.setScreenAndShow(bookOpening(client.gui.screen()));
                }
            }
            if (!bookKeyDown(client)) bookKeyReady = true;
            while (openBook.consumeClick()) {
                if (bookKeyReady && client.player != null && client.gui.screen() == null) {
                    // Vanilla's Social Interactions also defaults to P. Handle the
                    // shared click here, before the vanilla screen can open.
                    if (openBook.same(client.options.keySocialInteractions)) {
                        while (client.options.keySocialInteractions.consumeClick()) {
                            // Consume the duplicate for this physical key press.
                        }
                    }
                    bookKeyReady = false;
                    client.setScreenAndShow(bookOpening(null));
                }
            }
            if (keyPresses.fresh(controls.viewfinder())) {
                camera.toggleViewfinder(client);
            }
            camera.inputs(client);
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (tour != null && tour.running()) {
                tour.tick(client);
                return;
            }
            explainLoadProblem(client);
            introduce(client);
            camera.tick(client);
            showHiddenToasts(client);
            if (!camera.active(client)) {
                synchronized (store) { tracker.tick(client); }
            }
            achievements.evaluateChanges(client);
            long now = System.nanoTime();
            if (client.level == null || client.player == null || client.gui.screen() != null) {
                idleSince = 0;
            } else if (idleSince == 0) {
                idleSince = now;
            } else if (now - idleSince >= Duration.ofSeconds(5).toNanos()) {
                skinFetch.pollAutomatic();
            }
            if (now - lastSave >= SAVE_INTERVAL) {
                com.playerdex.data.LocalFiles.submit(() -> { store.save(); achievementLog.save(); return null; });
                lastSave = now;
            }
        });
        ClientLifecycleEvents.CLIENT_STOPPING.register(client -> {
            if (tour != null) tour.abort(client);
            skinFetch.shutdown();
            camera.close(client);
            achievements.evaluateChanges(client);
            com.playerdex.data.LocalFiles.submit(() -> { store.save(); achievementLog.save(); return null; }).join();
        });
    }

    public static void observeSavedSubject(Minecraft client, java.util.UUID id, net.minecraft.world.entity.player.PlayerSkin skin) {
        var connection = client.getConnection();
        if (instance != null && connection != null) {
            synchronized (instance.store) {
                instance.tracker.observeIdentity(client, id, skin);
            }
        }
    }

    public static com.playerdex.skin.SkinFetchQueue skinFetch() {
        return instance.skinFetch;
    }

    private int requestTour(Minecraft client, String arguments) {
        if (client.level == null || client.player == null) return 0;
        if (requestedTour != null || tour.running()) return 0;
        try {
            requestedTour = com.playerdex.screen.ScreenshotTour.Options.parse(arguments);
            return 1;
        } catch (IllegalArgumentException invalid) {
            client.gui.hud.getChat().addClientSystemMessage(Component.translatable("playerdex.tour.usage"));
            return 0;
        }
    }

    public static com.playerdex.screen.ScreenshotTour tour() {
        return instance == null ? null : instance.tour;
    }

    /** The Book key also closes the Book, the way the inventory key closes the inventory. */
    public static boolean closeBook(Screen screen, net.minecraft.client.input.KeyEvent event) {
        var client = Minecraft.getInstance();
        if (instance == null || client.player == null || !instance.controls.book().matches(event)
                || screen.getFocused() instanceof net.minecraft.client.gui.components.EditBox) return false;
        if (instance.bookKeyReady) {
            instance.bookKeyReady = false;
            client.setScreenAndShow(null);
        }
        return true;
    }

    /** Key repeats look like new presses. Holding the Book key should only open or close the Book once. */
    private boolean bookKeyDown(Minecraft client) {
        var key = com.mojang.blaze3d.platform.InputConstants.getKey(controls.book().saveString());
        return com.playerdex.compat.GameCompat.isKeyboard(key) && !controls.book().isUnbound()
                && com.playerdex.compat.GameCompat.isKeyDown(client.getWindow(), key);
    }

    public static Component bookKeyName() {
        return instance.controls.book().isUnbound() ? null : com.playerdex.screen.Keycaps.name(instance.controls.book());
    }

    public static Component cameraKeyName() {
        return com.playerdex.screen.Keycaps.name(instance.controls.viewfinder());
    }

    /** The achievements that belong to a Dex. The live Dex keeps one shared copy in memory. */
    public static AchievementLog achievements(DexStore dex) {
        return instance != null && instance.store == dex ? instance.achievementLog : AchievementLog.load(dex.folder().resolve("achievements.json"));
    }

    public static PlayerCamera camera() {
        if (instance == null) return null;
        var tour = instance.tour;
        return tour != null && tour.running() ? tour.camera() : instance.camera;
    }

    public static Screen settings(Screen parent) {
        return settings(parent, instance.store);
    }

    public static Screen settings(Screen parent, DexStore store) {
        return new DexSettingsScreen(parent, store, instance.controls, instance::bookOpening);
    }

    public static void showBook(Minecraft client) {
        client.setScreenAndShow(instance.bookOpening(null));
    }

    public static void showPhoto(Minecraft client, PhotoStore.SavedPhoto photo) {
        var book = instance.book(null);
        client.setScreenAndShow(book.photoGallery(photo.owner(), photo.filename()));
    }

    private Screen bookOpening(Screen parent) {
        var book = book(parent);
        var option = com.playerdex.data.CameraPreferences.Option.WELCOME_SEEN;
        return store.cameraSettings().preferences().enabled(option)
                ? book : new com.playerdex.screen.WelcomeScreen(parent, book, store, controls);
    }

    private DexBookScreen book(Screen parent) {
        return new DexBookScreen(store, tracker, photos, achievementLog, parent);
    }
}
