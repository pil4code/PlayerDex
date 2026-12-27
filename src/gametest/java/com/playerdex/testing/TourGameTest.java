package com.playerdex.testing;

import com.mojang.blaze3d.platform.InputConstants;
import com.playerdex.PlayerDexClient;
import com.playerdex.data.DexEntry;
import com.playerdex.data.DexStore;
import com.playerdex.data.PhotoAspect;
import com.playerdex.data.PhotoStore;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;

import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

public final class TourGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext test) {
        if (!Boolean.getBoolean("playerdex.test.tour")) return;
        boolean timingOnly = Boolean.getBoolean("playerdex.test.tour.real");
        String options = System.getProperty("playerdex.test.tour.options", timingOnly ? "quick" : "full");
        var spec = com.playerdex.screen.ScreenshotTour.Options.parse(options);
        test.waitForScreen(TitleScreen.class);
        var tour = PlayerDexClient.tour();
        if (tour == null) throw new AssertionError("The isolated tour profile has not enabled its maintainer tools.");
        try (var world = test.worldBuilder().create()) {
            world.getServer().runCommand("fill -16 109 -4 16 109 28 minecraft:stone");
            world.getServer().runCommand("tp @p 0.5 110 0.5 0 0");
            test.waitFor(client -> client.player != null && Math.abs(client.player.getY() - 110) < 0.1
                    && ClientCommands.getActiveDispatcher() != null);
            var dex = test.computeOnClient(TourGameTest::dex);
            var path = test.computeOnClient(client -> client.gameDirectory.toPath().resolve("playerdex/tour"));
            if (!timingOnly && spec.dataset() == com.playerdex.data.TourData.Dataset.REAL) addFixtures(dex);
            test.waitTicks(5);
            var saved = test.computeOnClient(client -> new Snapshot(client.options.guiScale().get(),
                    client.options.getCameraType(), client.gui.screen(), client.mouseHandler.isMouseGrabbed(), dex.cameraSettings(),
                    client.getWindow().getScreenWidth(), client.getWindow().getScreenHeight()));
            long started = System.nanoTime();
            test.runOnClient(client -> {
                try {
                    int result = ClientCommands.getActiveDispatcher().execute("playerdex_tour " + options,
                            (FabricClientCommandSource) client.getConnection().getSuggestionsProvider());
                    if (result != 1) throw new AssertionError("Local tour command was rejected");
                } catch (com.mojang.brigadier.exceptions.CommandSyntaxException failure) { throw new AssertionError(failure); }
            });
            test.waitFor(client -> tour.running());
            test.waitFor(client -> !tour.running() && manifest(path) != null, 12000);
            var report = Files.readString(manifest(path));
            System.out.printf(java.util.Locale.ROOT, "PlayerDex %s %s tour: %.2f s%n", spec.dataset(),
                    spec.full() ? "full" : "quick", (System.nanoTime() - started) / 1_000_000_000.0);
            System.out.println("PlayerDex inspected tour manifest: " + report.lines().filter(line -> line.contains(".png") || line.contains(".jpg")).count() + " screenshots");
            if (!report.contains("\nComplete\n")) throw new AssertionError("Tour did not complete: " + report);
            if (!report.contains("Minecraft " + net.minecraft.SharedConstants.getCurrentVersion().name() + " · PlayerDex ") || !report.contains("Framebuffer") || !report.contains("GUI scales"))
                throw new AssertionError("The tour manifest is missing the build and viewport context");
            if (!report.contains("Missing glyph check"))
                throw new AssertionError("The tour manifest is missing the glyph check");
            for (int gui = spec.full() ? 1 : 2; gui <= (spec.full() ? 4 : 3); gui++) {
                var required = new java.util.ArrayList<>(List.of("dex_default", "settings_bottom",
                        "camera_mini", "camera_mini_hover", "minimal_portrait", "camera_menu_more", "welcome", "dex_empty",
                        "gallery_empty", "dex_no_matches", "profile_default", "profile_photo_picker", "profile_customized",
                        "editor_players", "editor_looked_up", "editor_tags", "data_privacy", "confirm_reset_dex",
                        "share_card_profile", "backup", "achievement_tooltip_locked", "camera_shutter_mid", "toast_achievement"));
                if (spec.dataset() == com.playerdex.data.TourData.Dataset.STRESS)
                    required.addAll(List.of("gallery_viewer", "viewer_portrait", "achievement_tooltip_earned",
                            "confirm_delete_photo", "dex_high_contrast", "camera_develop_mid"));
                String extension = spec.lossless() ? ".png" : ".jpg";
                for (String shot : required) {
                    if (!report.contains("_" + shot + "_gui" + gui + extension))
                        throw new AssertionError("Missing " + shot + " at GUI scale " + gui);
                }
            }
            test.runOnClient(client -> {
                var current = new Snapshot(client.options.guiScale().get(), client.options.getCameraType(),
                        client.gui.screen(), client.mouseHandler.isMouseGrabbed(), dex.cameraSettings(),
                        client.getWindow().getScreenWidth(), client.getWindow().getScreenHeight());
                if (!saved.equals(current)) throw new AssertionError("The tour did not restore the original client state");
            });
            if (!timingOnly) verifyPickup(test, saved.guiScale());
        } catch (IOException failure) { throw new AssertionError(failure); }
    }

    private static void verifyPickup(ClientGameTestContext test, int savedScale) {
        try {
            test.runOnClient(client -> {
                com.playerdex.screen.BookStatsGameTest.setScale(client, 1);
                PlayerDexClient.showBook(client);
            });
            if (test.computeOnClient(client -> client.gui.screen() instanceof com.playerdex.screen.WelcomeScreen)) {
                test.waitForScreen(com.playerdex.screen.WelcomeScreen.class);
                test.clickScreenButton("playerdex.welcome.done");
                if (!test.computeOnClient(client -> dex(client).cameraSettings().preferences()
                        .enabled(com.playerdex.data.CameraPreferences.Option.WELCOME_SEEN))) {
                    throw new AssertionError("Welcome choice was not remembered");
                }
            }
            test.waitForScreen(com.playerdex.screen.DexBookScreen.class);
            test.runOnClient(client -> {
                var button = client.gui.screen().children().stream()
                        .filter(net.minecraft.client.gui.components.AbstractButton.class::isInstance)
                        .map(net.minecraft.client.gui.components.AbstractButton.class::cast)
                        .filter(widget -> widget.getMessage().getString().equals(com.playerdex.UiText.get("screen.playerdex.take_photos")))
                        .findFirst().orElseThrow();
                button.onPress(new net.minecraft.client.input.KeyEvent(InputConstants.KEY_RETURN, 0, 0));
            });
            test.waitFor(client -> client.gui.screen() == null && PlayerDexClient.camera().active(client));
        } finally {
            test.runOnClient(client -> {
                PlayerDexClient.camera().close(client);
                com.playerdex.screen.BookStatsGameTest.setScale(client, savedScale);
            });
        }
    }

    private static Path manifest(Path folder) {
        if (!Files.isDirectory(folder)) return null;
        try (var list = Files.list(folder)) {
            return list.sorted(java.util.Comparator.reverseOrder()).findFirst().map(run -> run.resolve("manifest.md"))
                    .filter(Files::isRegularFile).orElse(null);
        } catch (IOException failure) { throw new AssertionError(failure); }
    }

    private static DexStore dex(Minecraft client) {
        try {
            var field = PlayerDexClient.camera().getClass().getDeclaredField("dex");
            field.setAccessible(true);
            return (DexStore) field.get(PlayerDexClient.camera());
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static void addFixtures(DexStore dex) throws IOException {
        var id = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
        long now = System.currentTimeMillis();
        dex.put(new DexEntry(id, "Ivy", now - 400000, now, 12, "unknown", List.of()).withFavorite(true));
        dex.put(new DexEntry(UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb"),
                "LocalFixture", now - 800000, now - 1000, 3, "unknown", List.of()));
        var roster = dex.rarityList();
        roster.setTag(new com.playerdex.data.RarityList.TagDefinition("tour-fixture", "Tour fixture", "moss", "star"));
        roster.update(new com.playerdex.data.RarityList.Ref(id, "Ivy"), row ->
                new com.playerdex.data.RarityList.Player(row.uuid(), row.name(),
                        com.playerdex.collection.Rarity.RARE, "", List.of("tour-fixture")));
        roster.set(UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb"), "LocalFixture",
                com.playerdex.collection.Rarity.COMMON);
        var photo = new BufferedImage(700, 432, BufferedImage.TYPE_INT_RGB);
        var g = photo.createGraphics();
        try {
            g.setPaint(new GradientPaint(0, 0, new Color(0x8EBDE3), 700, 432, new Color(0x466D49)));
            g.fillRect(0, 0, 700, 432);
        } finally { g.dispose(); }
        var photos = new PhotoStore(dex.folder().resolve("photos"), dex);
        photos.add(List.of(new PhotoStore.Subject(id, "Ivy")), now, 1, false, 1, PhotoAspect.WIDE, photo);
        photos.add(List.of(new PhotoStore.Subject(DexStore.ME, "Self")), now + 1, 1, false, 1, PhotoAspect.WIDE, photo);

    }

    private record Snapshot(int guiScale, net.minecraft.client.CameraType perspective,
            net.minecraft.client.gui.screens.Screen screen, boolean grabbed, com.playerdex.data.CameraSettings settings,
            int width, int height) {}
}
