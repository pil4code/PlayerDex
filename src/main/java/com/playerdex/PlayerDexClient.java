package com.playerdex;

import com.playerdex.camera.PlayerCamera;
import net.minecraft.network.chat.Component;
import com.playerdex.collection.AchievementTracker;
import com.playerdex.data.AchievementLog;
import com.playerdex.data.DexStore;
import com.playerdex.data.PhotoStore;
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
    private static final net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId TIP =
            new net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId();
    private static final net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId NEW_ENTRY =
            new net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId();

    public static void newEntryToast(Minecraft client, String username) {
        net.minecraft.client.gui.components.toasts.SystemToast.addOrUpdate(client.gui.toastManager(), NEW_ENTRY,
                Component.translatable("playerdex.settings.new_entry"), Component.literal(username));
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
    private com.playerdex.screen.ScreenshotTour tour;
    private Boolean requestedTour;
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
            tour = new com.playerdex.screen.ScreenshotTour(store, photos, controls, this::book);
            ClientCommandRegistrationCallback.EVENT.register((dispatcher, registryAccess) ->
                    dispatcher.register(ClientCommands.literal("playerdex_tour")
                            .executes(context -> requestTour(context.getSource().getClient(), false))
                            .then(ClientCommands.literal("quick").executes(context -> requestTour(context.getSource().getClient(), false)))
                            .then(ClientCommands.literal("full").executes(context -> requestTour(context.getSource().getClient(), true)))));
        }
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.JOIN.register((handler, sender, client) -> {
            camera.close(client);
        });
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
            if (tour != null) tour.abort(client);
            camera.close(client);
            idleSince = 0;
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
                boolean full = requestedTour;
                requestedTour = null;
                tour.start(client, full);
            }
            if (tour != null && tour.running()) return;
            while (controls.pause().consumeClick()) {
                store.cycleCameraOption(com.playerdex.data.CameraPreferences.Option.PAUSED);
                client.gui.hud.setOverlayMessage(Component.translatable(store.cameraSettings().preferences().enabled(
                        com.playerdex.data.CameraPreferences.Option.PAUSED) ? "playerdex.pause.on" : "playerdex.pause.off"), false);
            }
            if (client.player != null && EncounterTracker.allowed(client, store)) {
                var pref = store.cameraSettings().preferences();
                if (pref.enabled(com.playerdex.data.CameraPreferences.Option.TIPS) && !pref.enabled(com.playerdex.data.CameraPreferences.Option.TIP_SEEN)) {
                    net.minecraft.client.gui.components.toasts.SystemToast.add(client.gui.toastManager(), TIP,
                            Component.translatable("playerdex.ui.playerdex"), Component.translatable("playerdex.tip",
                                    controls.book().getTranslatedKeyMessage(), controls.viewfinder().getTranslatedKeyMessage()));
                    store.cycleCameraOption(com.playerdex.data.CameraPreferences.Option.TIP_SEEN);
                }
            }
            if (camera.isSelfie(client)) {
                while (client.options.keyTogglePerspective.consumeClick()) {
                    // The vanilla setting beneath the temporary view stays intact.
                }
            }
            if (openFromCommand && !(client.gui.screen() instanceof ChatScreen)) {
                openFromCommand = false;
                if (client.player != null) {
                    client.setScreenAndShow(book(client.gui.screen()));
                }
            }
            while (openBook.consumeClick()) {
                if (client.player != null && client.gui.screen() == null) {
                    // Vanilla's Social Interactions also defaults to P. Handle the
                    // shared click here, before the vanilla screen can open.
                    if (openBook.same(client.options.keySocialInteractions)) {
                        while (client.options.keySocialInteractions.consumeClick()) {
                            // Consume the duplicate for this physical key press.
                        }
                    }
                    client.setScreenAndShow(book(null));
                }
            }
            while (controls.viewfinder().consumeClick()) {
                camera.toggleViewfinder(client);
            }
            camera.inputs(client);
        });
        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            if (tour != null && tour.running()) {
                tour.tick(client);
                return;
            }
            camera.tick(client);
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

    private int requestTour(Minecraft client, boolean full) {
        if (client.level == null || client.player == null) return 0;
        if (requestedTour != null || tour.running()) return 0;
        requestedTour = full;
        return 1;
    }

    public static com.playerdex.screen.ScreenshotTour tour() {
        return instance == null ? null : instance.tour;
    }

    public static Component cameraKeyName() {
        return instance.controls.viewfinder().getTranslatedKeyMessage();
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
        return new DexSettingsScreen(parent, store, instance.controls, instance::book);
    }

    public static void showBook(Minecraft client) {
        client.setScreenAndShow(instance.book(null));
    }

    public static void showPhoto(Minecraft client, PhotoStore.SavedPhoto photo) {
        var book = instance.book(null);
        client.setScreenAndShow(book.photoGallery(photo.owner(), photo.filename()));
    }

    private DexBookScreen book(Screen parent) {
        return new DexBookScreen(store, tracker, photos, achievementLog, parent);
    }
}
