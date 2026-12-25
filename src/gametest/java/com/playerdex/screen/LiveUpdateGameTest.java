package com.playerdex.screen;

import com.playerdex.PlayerDexClient;
import com.playerdex.camera.PlayerCamera;
import com.playerdex.data.AchievementLog;
import com.playerdex.data.CameraPreferences.Option;
import com.playerdex.data.DexEntry;
import com.playerdex.data.DexStore;
import com.playerdex.data.PhotoStore;
import com.playerdex.testing.CameraLoadTest;
import com.playerdex.tracking.EncounterTracker;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.TitleScreen;
import org.lwjgl.glfw.GLFW;

import java.util.List;
import java.util.UUID;

/** The Book and camera while players keep arriving in the background. */
public final class LiveUpdateGameTest implements FabricClientGameTest {
    private static final UUID ALICE = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID BOB = UUID.fromString("22222222-2222-4222-8222-222222222222");

    @Override public void runTest(ClientGameTestContext context) {
        if (Boolean.getBoolean("playerdex.test.tour.real")) return;
        context.waitForScreen(TitleScreen.class);
        notes(context);
        messages(context);
        welcome(context);
        context.setScreen(TitleScreen::new);
        photoSurvivesClosing(context);
    }

    private static void notes(ClientGameTestContext context) {
        var dex = open(context, entry(ALICE, "Alice", 1000, ""));
        focusNote(context, 0);
        context.getInput().typeChars("met at");
        for (int i = 0; i < 40; i++) dex.put(entry(UUID.randomUUID(), "New" + i, 2000 + i, ""));
        context.waitTicks(3);
        context.getInput().typeChars(" hub");
        context.waitTicks(2);
        check(dex.get(ALICE).note().equals("met at hub")
                && dex.entries().stream().noneMatch(e -> !e.uuid().equals(ALICE) && !e.note().isEmpty()), "New players moved the note");

        dex = open(context, entry(ALICE, "Alice", 1000, "abcdef"));
        focusNote(context, 2);
        context.getInput().typeChars("X");
        dex.put(entry(BOB, "Bob", 500, ""));
        context.waitTicks(3);
        context.getInput().typeChars("Y");
        context.waitTicks(2);
        check(dex.get(ALICE).note().equals("abXYcdef"), "The cursor moved: " + dex.get(ALICE).note());

        dex = open(context, entry(ALICE, "Alice", 1000, "q"), entry(BOB, "Bob", 500, "keep"));
        context.clickScreenButton("playerdex.ribbon.note");
        context.waitTicks(2);
        focusNote(context, 1);
        context.getInput().pressKey(GLFW.GLFW_KEY_BACKSPACE);
        context.waitTicks(3);
        context.getInput().typeChars("new");
        context.waitTicks(2);
        check(dex.get(ALICE).note().equals("new") && dex.get(BOB).note().equals("keep"), "The Notes filter moved the note");
    }

    private static void welcome(ClientGameTestContext context) {
        var dex = context.computeOnClient(client -> DexStore.load(client.gameDirectory.toPath()
                .resolve("live-update-fixture/" + UUID.randomUUID() + "/dex.json")));
        var controls = (com.playerdex.DexControls) field(PlayerCamera.class, PlayerDexClient.camera(), "controls");
        context.setScreen(() -> new WelcomeScreen(null, new DexBookScreen(dex, new EncounterTracker(dex),
                new PhotoStore(dex.folder().resolve("photos"), dex), AchievementLog.load(dex.folder().resolve("achievements.json"))), dex, controls));
        context.waitForScreen(WelcomeScreen.class);
        context.waitTicks(2);
        screenshot(context, "live-welcome");
        context.getInput().pressKey(GLFW.GLFW_KEY_ESCAPE);
        context.waitForScreen(DexBookScreen.class);
        check(dex.cameraSettings().preferences().enabled(Option.WELCOME_SEEN), "Escape did not finish the welcome");
    }

    private static void messages(ClientGameTestContext context) {
        int scale = context.computeOnClient(client -> client.options.guiScale().get());
        try {
            context.runOnClient(client -> BookStatsGameTest.setScale(client, 2));
            var dex = open(context);
            screenshot(context, "live-empty-book");
            context.setScreen(() -> new DataScreen(new TitleScreen(), dex));
            context.waitForScreen(DataScreen.class);
            context.waitTicks(5);
            screenshot(context, "live-data");
            check(dex.cameraSettings().maxPhotosPerPlayer() == 20, "Unexpected default photo limit");
            dex.updateCameraSettings(dex.cameraSettings().withLimits(24, 100, true));
            context.setScreen(() -> new DataScreen(new TitleScreen(), dex));
            context.waitForScreen(DataScreen.class);
            context.runOnClient(client -> client.gui.screen().children().stream()
                    .filter(child -> child instanceof net.minecraft.client.gui.components.Button button
                            && button.getMessage().getString().startsWith("Photos per player"))
                    .map(net.minecraft.client.gui.components.Button.class::cast).findFirst().orElseThrow()
                    .onPress(new net.minecraft.client.input.KeyEvent(GLFW.GLFW_KEY_ENTER, 0, 0)));
            context.waitForScreen(SafeConfirmation.class);
            check(!confirmReady(context), "A double-click could confirm a delete");
            context.waitTicks(SafeConfirmation.DELAY_TICKS + 2);
            check(confirmReady(context), "The confirm button never unlocked");
            screenshot(context, "live-photo-limit");
            context.clickScreenButton("gui.cancel");
            context.waitForScreen(DataScreen.class);
            check(dex.cameraSettings().maxPhotosPerPlayer() == 100, "Cancel changed the photo limit");

            var newer = context.computeOnClient(client -> client.gameDirectory.toPath()
                    .resolve("live-update-fixture/" + UUID.randomUUID() + "/dex.json"));
            try {
                java.nio.file.Files.createDirectories(newer.getParent());
                java.nio.file.Files.writeString(newer, "{\"formatVersion\":99,\"entries\":{}}");
            } catch (java.io.IOException failure) { throw new AssertionError(failure); }
            open(context, DexStore.load(newer));
            screenshot(context, "live-read-only");
        } finally { context.runOnClient(client -> BookStatsGameTest.setScale(client, scale)); }
    }

    private static boolean confirmReady(ClientGameTestContext context) {
        return context.computeOnClient(client -> client.gui.screen().children().stream()
                .filter(net.minecraft.client.gui.components.Button.class::isInstance).map(net.minecraft.client.gui.components.Button.class::cast)
                .allMatch(button -> button.active));
    }

    private static void screenshot(ClientGameTestContext context, String name) {
        context.takeScreenshot(net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions.of(name).disableCounterPrefix());
    }

    private static void photoSurvivesClosing(ClientGameTestContext context) {
        try (var world = context.worldBuilder().create()) {
            world.getServer().runCommand("fill -16 109 -4 16 109 28 minecraft:stone");
            world.getServer().runCommand("tp @p 0.5 110 0.5 0 0");
            context.waitFor(client -> client.player != null && Math.abs(client.player.getY() - 110) < 0.1);
            var camera = PlayerDexClient.camera();
            var dex = (DexStore) field(PlayerCamera.class, camera, "dex");
            // A crashed run can leave its two-block limit in the test profile.
            var saved = dex.cameraSettings();
            var old = saved.withLimits(48, saved.maxPhotosPerPlayer(), saved.savedMessage());
            try {
                context.runOnClient(client -> {
                    dex.updateCameraSettings(old);
                    dex.updateCameraPreferences(old.preferences().with(Option.SCOPE, "all"));
                    CameraLoadTest.spawn(client, UUID.randomUUID(), "Target", 0.5, 5, 1900000001);
                });
                int interrupted = 0;
                for (int shot = 0; shot < 8 && interrupted < 3; shot++) {
                    long before = dex.lifetimePhotos();
                    context.runOnClient(client -> camera.toggleViewfinder(client));
                    context.waitTicks(20);
                    context.runOnClient(client -> camera.request(client));
                    // A quick readback can finish between two ticks. That shot is saved, but proves nothing about closing early.
                    boolean caught = false;
                    for (int tick = 0; tick < 40 && !caught && dex.lifetimePhotos() == before; tick++) {
                        caught = context.computeOnClient(client -> {
                            if (field(PlayerCamera.class, camera, "pending") == null) return false;
                            camera.exit();
                            return true;
                        });
                        if (!caught) context.waitTick();
                    }
                    if (caught) interrupted++;
                    else {
                        var message = field(field(PlayerCamera.class, camera, "feedback").getClass(), field(PlayerCamera.class, camera, "feedback"), "message");
                        check(dex.lifetimePhotos() == before + 1, "The shutter took no photo: " + message);
                        System.out.println("PlayerDex shot " + shot + " was saved before the camera could close");
                        context.runOnClient(client -> camera.exit());
                    }
                    context.waitFor(client -> dex.lifetimePhotos() == before + 1, 100);
                    check(!context.computeOnClient(camera::active), "Saving reopened the camera");
                }
                check(interrupted == 3, "Only " + interrupted + " shots were interrupted");
                firstPlayerFindings(context, camera, dex);
            } finally {
                context.runOnClient(client -> { camera.close(client); dex.updateCameraSettings(old); });
            }
        }
    }

    private static void firstPlayerFindings(ClientGameTestContext context, PlayerCamera camera, DexStore dex) {
        context.waitTicks(20);
        context.runOnClient(client -> camera.toggleViewfinder(client));
        context.waitTicks(20);
        screenshot(context, "live-camera");
        context.runOnClient(client -> {
            // Drop the toast from the earlier photos, which appeared once the camera was lowered.
            client.gui.toastManager().clear();
            PlayerDexClient.newEntryToast(client, UUID.randomUUID(), "Held");
        });
        context.waitTicks(5);
        check(context.computeOnClient(client -> client.gui.toastManager().getToast(BookToast.class, new BookToast(
                net.minecraft.network.chat.Component.empty(), net.minecraft.network.chat.Component.empty(), null).getToken()) == null),
                "A toast ran behind the raised camera");
        context.getInput().pressKey(GLFW.GLFW_KEY_F5);
        context.waitTicks(3);
        check(context.computeOnClient(camera::isSelfie), "The perspective key did not start a selfie");
        long before = dex.lifetimePhotos();
        context.runOnClient(client -> camera.request(client));
        context.waitFor(client -> dex.lifetimePhotos() == before + 1, 100);
        context.waitTicks(3);
        screenshot(context, "live-selfie");
        context.getInput().pressKey(GLFW.GLFW_KEY_F5);
        context.waitTicks(3);
        check(!context.computeOnClient(camera::isSelfie), "The perspective key did not end the selfie");
        // Look at the player from beyond the limit.
        var near = dex.cameraSettings();
        dex.updateCameraSettings(near.withLimits(2, near.maxPhotosPerPlayer(), near.savedMessage()));
        context.waitTicks(20);
        context.runOnClient(client -> camera.request(client));
        context.waitTicks(10);
        var feedback = field(PlayerCamera.class, camera, "feedback");
        var message = (net.minecraft.network.chat.Component) field(feedback.getClass(), feedback, "message");
        check(message != null && message.getString().equals(com.playerdex.UiText.get("playerdex.camera.too_far")), "Wrong distance message: " + message);
        screenshot(context, "live-too-far");
        context.runOnClient(client -> camera.exit());
        context.waitTicks(12);
        screenshot(context, "live-toast");
        // Close the Book with its own key. Repeats of a held key must not reopen it.
        dex.updateCameraPreferences(dex.cameraSettings().preferences().with(Option.WELCOME_SEEN, "on"));
        // An upgraded profile keeps its old binding, so press whichever key opens the Book.
        var controls = (com.playerdex.DexControls) field(PlayerCamera.class, camera, "controls");
        int bookKey = com.mojang.blaze3d.platform.InputConstants.getKey(controls.book().saveString()).getValue();
        context.getInput().holdKey(bookKey);
        context.waitForScreen(DexBookScreen.class);
        for (int i = 0; i < 6; i++) {
            context.runOnClient(client -> {
                if (client.gui.screen() != null) client.gui.screen().keyPressed(new net.minecraft.client.input.KeyEvent(bookKey, 0, 0));
            });
            context.waitTick();
        }
        check(context.computeOnClient(client -> client.gui.screen() instanceof DexBookScreen), "Holding the Book key closed the Book again");
        context.getInput().releaseKey(bookKey);
        context.waitTicks(2);
        context.getInput().pressKey(bookKey);
        context.waitTicks(3);
        check(context.computeOnClient(client -> client.gui.screen() == null), "The Book key did not close the Book");
    }

    private static DexStore open(ClientGameTestContext context, DexEntry... entries) {
        var dex = context.computeOnClient(client -> DexStore.load(client.gameDirectory.toPath()
                .resolve("live-update-fixture/" + UUID.randomUUID() + "/dex.json")));
        List.of(entries).forEach(dex::put);
        return open(context, dex);
    }

    private static DexStore open(ClientGameTestContext context, DexStore dex) {
        context.setScreen(() -> new DexBookScreen(dex, new EncounterTracker(dex), new PhotoStore(dex.folder().resolve("photos"), dex),
                AchievementLog.load(dex.folder().resolve("achievements.json"))));
        context.waitForScreen(DexBookScreen.class);
        context.waitTicks(2);
        return dex;
    }

    private static void focusNote(ClientGameTestContext context, int cursor) {
        context.runOnClient(client -> {
            var screen = client.gui.screen();
            var note = (EditBox) field(DexBookScreen.class, screen, "note");
            screen.setFocused(note);
            note.setCursorPosition(cursor);
            note.setHighlightPos(cursor);
        });
    }

    private static DexEntry entry(UUID id, String name, long lastSeen, String note) {
        return new DexEntry(id, name, 1, lastSeen, 1, "unknown", List.of()).withNote(note);
    }

    private static Object field(Class<?> owner, Object target, String name) {
        try {
            var field = owner.getDeclaredField(name);
            field.setAccessible(true);
            return field.get(target);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
