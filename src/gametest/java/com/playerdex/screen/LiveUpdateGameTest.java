package com.playerdex.screen;

import com.mojang.blaze3d.platform.InputConstants;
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
        backups(context);
        cards(context);
        secrets(context);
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
        context.getInput().pressKey(InputConstants.KEY_BACKSPACE);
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
        context.getInput().pressKey(InputConstants.KEY_ESCAPE);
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
                    .onPress(new net.minecraft.client.input.KeyEvent(InputConstants.KEY_RETURN, 0, 0)));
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
                timerAndLooks(context, camera, dex);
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
        context.getInput().pressKey(InputConstants.KEY_F5);
        context.waitTicks(3);
        check(context.computeOnClient(camera::isSelfie), "The perspective key did not start a selfie");
        long before = dex.lifetimePhotos();
        context.runOnClient(client -> camera.request(client));
        context.waitFor(client -> dex.lifetimePhotos() == before + 1, 100);
        context.waitTicks(3);
        screenshot(context, "live-selfie");
        context.getInput().pressKey(InputConstants.KEY_F5);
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

    private static void backups(ClientGameTestContext context) {
        int scale = context.computeOnClient(client -> client.options.guiScale().get());
        try {
            context.runOnClient(client -> BookStatsGameTest.setScale(client, 2));
            var dex = open(context, entry(ALICE, "Alice", 1000, "hub"));
            var root = context.computeOnClient(client -> dex.folder().resolve("game"));
            var backup = new com.playerdex.data.DexBackup(dex, new PhotoStore(dex.folder().resolve("photos"), dex),
                    PlayerDexClient.achievements(dex), root);
            context.setScreen(() -> new BackupScreen(new TitleScreen(), backup));
            context.waitForScreen(BackupScreen.class);
            context.waitTicks(5);
            screenshot(context, "live-backup-empty");
            context.clickScreenButton("playerdex.backup.save");
            context.waitFor(client -> fileButton(client) != null, 200);
            context.waitTicks(3);
            screenshot(context, "live-backup-saved");
            dex.put(entry(BOB, "Bob", 2000, ""));
            dex.update(ALICE, entry -> entry.withNote("changed"));
            context.runOnClient(client -> fileButton(client).onPress(new net.minecraft.client.input.KeyEvent(InputConstants.KEY_RETURN, 0, 0)));
            context.waitForScreen(SafeConfirmation.class);
            context.waitTicks(SafeConfirmation.DELAY_TICKS + 2);
            screenshot(context, "live-backup-confirm");
            context.clickScreenButton("playerdex.backup.restore");
            context.waitFor(client -> dex.get(BOB) == null && dex.get(ALICE).note().equals("hub"), 200);
            context.waitTicks(10);
            screenshot(context, "live-backup-restored");
            try { check(backup.list().size() == 2, "The replaced Dex was not backed up first"); }
            catch (java.io.IOException failure) { throw new AssertionError(failure); }
        } finally { context.runOnClient(client -> BookStatsGameTest.setScale(client, scale)); }
    }

    private static net.minecraft.client.gui.components.Button fileButton(net.minecraft.client.Minecraft client) {
        if (!(client.gui.screen() instanceof BackupScreen)) return null;
        return client.gui.screen().children().stream().filter(net.minecraft.client.gui.components.Button.class::isInstance)
                .map(net.minecraft.client.gui.components.Button.class::cast)
                .filter(button -> button.active && button.getMessage().getString().matches(".*\\d.*")).findFirst().orElse(null);
    }

    private static void cards(ClientGameTestContext context) {
        int scale = context.computeOnClient(client -> client.options.guiScale().get());
        try {
            for (int size : new int[]{2, 4}) {
                context.runOnClient(client -> BookStatsGameTest.setScale(client, size));
                var renamed = entry(ALICE, "Alice", 1_760_000_000_000L, "private note").seenAs("Mia", 1_770_000_000_000L, 42);
                var dex = open(context, renamed);
                context.waitTicks(3);
                screenshot(context, "live-former-name-" + size);
                context.clickScreenButton("playerdex.card.button");
                context.waitForScreen(ShareCardScreen.class);
                context.waitFor(client -> ((ShareCardScreen) client.gui.screen()).ready(), 200);
                context.waitTicks(2);
                screenshot(context, "live-card-" + size);
                var folder = context.computeOnClient(client -> client.gameDirectory.toPath().resolve("screenshots/playerdex"));
                long before = cardFiles(folder);
                context.clickScreenButton("playerdex.photo.save");
                context.waitFor(client -> ((ShareCardScreen) client.gui.screen()).ready(), 200);
                check(cardFiles(folder) == before + 1, "The card was not saved");
                context.clickScreenButton("gui.back");
                context.waitForScreen(DexBookScreen.class);
                context.runOnClient(client -> ((DexBookScreen) client.gui.screen()).openTab(BookTheme.Tab.PROFILE));
                context.waitForScreen(ProfileScreen.class);
                context.waitTicks(20);
                screenshot(context, "live-profile-" + size);
                context.clickScreenButton("playerdex.card.profile_button");
                context.waitForScreen(ShareCardScreen.class);
                context.waitFor(client -> ((ShareCardScreen) client.gui.screen()).ready(), 200);
                screenshot(context, "live-profile-card-" + size);
            }
        } finally { context.runOnClient(client -> BookStatsGameTest.setScale(client, scale)); }
    }

    private static long cardFiles(java.nio.file.Path folder) {
        if (!java.nio.file.Files.isDirectory(folder)) return 0;
        try (var files = java.nio.file.Files.list(folder)) {
            return files.filter(file -> file.getFileName().toString().startsWith("PlayerDex-card-Mia-")).count();
        } catch (java.io.IOException failure) { throw new AssertionError(failure); }
    }

    private static void secrets(ClientGameTestContext context) {
        var dex = open(context, entry(ALICE, "Alice", 1000, ""));
        context.runOnClient(client -> ((DexBookScreen) client.gui.screen()).openTab(BookTheme.Tab.AWARDS));
        context.waitForScreen(AchievementScreen.class);
        var stats = com.playerdex.collection.DexStats.from(dex);
        context.runOnClient(client -> { for (var award : com.playerdex.collection.Achievement.DEFINITIONS) {
            String hidden = AchievementScreen.tooltip(new com.playerdex.collection.AchievementQuery.Patch(award, null), stats).getString();
            String earned = AchievementScreen.tooltip(new com.playerdex.collection.AchievementQuery.Patch(award, 1000L), stats).getString();
            check(hidden.contains(award.name()) != award.secret() && hidden.contains(award.description()) != award.secret(), "Locked text of " + award.id());
            check(earned.contains(award.name()) && earned.contains(award.description()), "Earned text of " + award.id());
        } });
    }

    private static void timerAndLooks(ClientGameTestContext context, PlayerCamera camera, DexStore dex) {
        var before = dex.cameraSettings();
        dex.updateCameraSettings(before.withLimits(48, before.maxPhotosPerPlayer(), before.savedMessage()));
        dex.updateCameraPreferences(dex.cameraSettings().preferences().with(Option.TIMER, "3").with(Option.LOOK, "mono"));
        context.runOnClient(client -> camera.toggleViewfinder(client));
        context.waitTicks(25);
        screenshot(context, "live-look-note");
        long photos = dex.lifetimePhotos();
        context.runOnClient(client -> camera.request(client));
        context.waitTicks(12);
        check((long) field(PlayerCamera.class, camera, "timerEnds") != 0, "The timer did not start");
        screenshot(context, "live-timer");
        context.runOnClient(client -> camera.request(client));
        check((long) field(PlayerCamera.class, camera, "timerEnds") == 0, "The shutter did not stop the timer");
        context.waitTicks(80);
        check(dex.lifetimePhotos() == photos, "A stopped timer still took a photo");
        context.runOnClient(client -> { camera.request(client); check(camera.escape() && camera.active(client), "Escape closed the camera instead of the timer"); });
        check((long) field(PlayerCamera.class, camera, "timerEnds") == 0, "Escape did not stop the timer");
        context.waitTicks(20);
        context.runOnClient(client -> camera.request(client));
        context.waitTicks(30);
        check(dex.lifetimePhotos() == photos, "The timer fired early");
        context.waitFor(client -> dex.lifetimePhotos() == photos + 1, 120);
        context.waitTicks(4);
        screenshot(context, "live-look-mono");
        context.runOnClient(client -> {
            var store = new PhotoStore(dex.folder().resolve("photos"), dex);
            var shot = store.latest();
            check(shot.metadata().look() == com.playerdex.data.PhotoLook.MONO, "The look was not saved with the photo");
            try {
                var image = com.playerdex.data.PhotoPng.readFull(store.path(shot.owner(), shot.filename()));
                var area = shot.metadata().region();
                for (int y = area.y(); y < area.y() + area.height(); y += 7) for (int x = area.x(); x < area.x() + area.width(); x += 7) {
                    int pixel = image.getRGB(x, y);
                    check((pixel & 255) == ((pixel >>> 8) & 255) && (pixel & 255) == ((pixel >>> 16) & 255), "Color in a black and white photo");
                }
            } catch (java.io.IOException failure) { throw new AssertionError(failure); }
            camera.exit();
        });
        dex.updateCameraSettings(before);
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
