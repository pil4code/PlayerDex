package com.playerdex.testing;

import com.mojang.authlib.GameProfile;
import com.playerdex.PlayerDexClient;
import com.playerdex.data.DexStore;
import com.playerdex.screen.DexBookScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.world.entity.player.PlayerSkin;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

public final class CameraLoadTest implements FabricClientGameTest {
    public static long start, total, frames;
    public void runTest(ClientGameTestContext test) {
        if (Boolean.getBoolean("playerdex.test.tour.real")) return;
        test.waitForScreen(TitleScreen.class);
        try (var world = test.worldBuilder().create()) {
            world.getServer().runCommand("fill -16 109 -4 16 109 28 minecraft:stone");
            world.getServer().runCommand("tp @p 0.5 110 0.5 0 0");
            test.waitFor(client -> client.player != null && Math.abs(client.player.getY()-110)<0.1);
            var dex = test.computeOnClient(client -> {
                try {
                    var field = PlayerDexClient.camera().getClass().getDeclaredField("dex");
                    field.setAccessible(true);
                    return (DexStore) field.get(PlayerDexClient.camera());
                } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
            });
            var old = dex.cameraSettings();
            try {
                test.runOnClient(client -> {
                    dex.updateCameraPreferences(old.preferences().with(com.playerdex.data.CameraPreferences.Option.SCOPE,"all"));
                    for (int i=0;i<200;i++) spawn(client,UUID.randomUUID(),"Local"+i,(i%20-10)*0.65,5+i/20,1900000000+i);
                    var tracker = new com.playerdex.tracking.EncounterTracker(dex);
                    for (int i=0;i<40;i++) tracker.tick(client);
                    long began=System.nanoTime();
                    for (int i=0;i<400;i++) tracker.tick(client);
                    System.out.printf(java.util.Locale.ROOT,"PlayerDex 200 avatars: %.3f ms per scan (20 ticks)%n",(System.nanoTime()-began)/20000000.0);
                    dex.updateViewfinder(true, null, null, null);
                    PlayerDexClient.camera().toggleViewfinder(client);
                    total=frames=0;
                });
                test.waitFor(client -> frames >= 100, 1200);
                test.runOnClient(client -> {
                    var camera = PlayerDexClient.camera();
                    if (!camera.adjustZoom(client, 1)) throw new AssertionError("Camera did not accept zoom");
                });
                test.waitFor(client -> PlayerDexClient.camera().renderFov(client, 70) < 69f);
                test.runOnClient(client -> PlayerDexClient.camera().adjustZoom(client, -1));
                test.waitFor(client -> PlayerDexClient.camera().renderFov(client, 70) > 69.9f);
                long previousPhotos = dex.lifetimePhotos();
                test.takeScreenshot(TestScreenshotOptions.of("playerdex-viewfinder"));
                test.runOnClient(client -> PlayerDexClient.camera().request(client));
                test.waitFor(client -> dex.lifetimePhotos() > previousPhotos, 240);
                // The integrated test world puts a known in-world translucent label near the lower aperture.
                // If it shows in the PNG while the viewfinder disappears, the two render stages are distinct.
                world.getServer().runCommand("summon minecraft:text_display 0.5 110.6 4.0 {text:{text:\"World text\",color:\"aqua\"},billboard:\"center\",background:1711276032}");
                test.waitTicks(26);
                test.runOnClient(client -> PlayerDexClient.camera().request(client));
                test.waitFor(client -> dex.lifetimePhotos() > previousPhotos + 1, 240);
                test.runOnClient(client -> {
                    verifyEscapeLayers(client);
                    System.out.printf(java.util.Locale.ROOT,"PlayerDex overlay: %.3f ms over %d frames%n",total/1000000.0/frames,frames);
                    for(int i=0;i<100;i++){
                        PlayerDexClient.camera().exit();
                        PlayerDexClient.camera().toggleViewfinder(client);
                    }
                    PlayerDexClient.camera().exit();

                });
                verifyPhotoViews(test, dex);
                verifyFreshCapture(test, dex);
                verifyCameraStyles(test, dex);
            } finally { test.runOnClient(client -> dex.updateCameraSettings(old)); }
        }
    }
    private static void verifyEscapeLayers(Minecraft client) {
        try {
            var camera = PlayerDexClient.camera();
            var action = com.playerdex.camera.CameraAction.class;
            var perform = camera.getClass().getDeclaredMethod("perform", Minecraft.class, action);
            var playback = camera.getClass().getDeclaredField("playback");
            var confirm = camera.getClass().getDeclaredField("confirmDelete");
            perform.setAccessible(true);
            playback.setAccessible(true);
            confirm.setAccessible(true);
            perform.invoke(camera, client, com.playerdex.camera.CameraAction.PLAYBACK);
            perform.invoke(camera, client, com.playerdex.camera.CameraAction.DELETE);
            if (!confirm.getBoolean(camera) || playback.get(camera) == null) throw new AssertionError("Playback did not arm Delete");
            camera.escape();
            if (confirm.getBoolean(camera) || playback.get(camera) == null) throw new AssertionError("Escape should dismiss only Delete");
            camera.escape();
            if (playback.get(camera) != null || !camera.active(client)) throw new AssertionError("Escape should dismiss only playback next");
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static void verifyFreshCapture(ClientGameTestContext test, DexStore dex) {
        var photos = new com.playerdex.data.PhotoStore(dex.folder().resolve("photos"), dex);
        var capture = photos.latest();
        if (capture == null || capture.metadata().region() == null || capture.metadata().quality() == null)
            throw new AssertionError("Fresh capture is missing picture geometry or quality");
        try {
            var image = javax.imageio.ImageIO.read(photos.path(capture.owner(), capture.filename()).toFile());
            var area = capture.metadata().region();
            if (!area.fits(image.getWidth(), image.getHeight())
                    || area.x() * 2 + area.width() != image.getWidth()
                    || image.getHeight() - area.y() - area.height() <= area.y()
                    || (image.getRGB(area.x() - 1, image.getHeight() - 1) & 0xFFFFFF) != 0xFFF9EE)
                throw new AssertionError("Fresh picture or polaroid dimensions are wrong");
            int center = image.getRGB(area.x() + area.width() / 2, area.y() + area.height() / 2);
            int varied = 0;
            for (int u = 1; u < 16; u++) for (int v = 1; v < 16; v++) {
                int pixel = image.getRGB(area.x() + area.width() * u / 16, area.y() + area.height() * v / 16);
                if ((pixel & 0xFFFFFF) != 0 && center != pixel) varied++;
            }
            if (varied < 25) throw new AssertionError("Captured world looks black or uniform");
            var dest = test.computeOnClient(client -> client.gameDirectory.toPath().resolve("screenshots/phase71-fresh-photo.png"));
            java.nio.file.Files.copy(photos.path(capture.owner(), capture.filename()), dest, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
        } catch (java.io.IOException ex) { throw new AssertionError(ex); }
    }

    private static void verifyCameraStyles(ClientGameTestContext test, DexStore dex) {
        var camera = PlayerDexClient.camera();
        int oldScale = test.computeOnClient(client -> client.options.guiScale().get());
        try {
            for (int scale : List.of(1, 2)) {
                test.runOnClient(client -> com.playerdex.screen.BookStatsGameTest.setScale(client, scale));
                for (String style : List.of("camera_body", "compact", "minimal")) {
                    test.runOnClient(client -> {
                        camera.close(client);
                        dex.updateCameraPreferences(dex.cameraSettings().preferences()
                                .with(com.playerdex.data.CameraPreferences.Option.STYLE, style));
                        camera.toggleViewfinder(client);
                    });
                    test.waitTicks(9);
                    test.takeScreenshot(TestScreenshotOptions.of("phase71-camera-" + style + "-gui-" + scale).disableCounterPrefix());
                }
                test.runOnClient(client -> {
                    camera.close(client);
                    dex.updateCameraPreferences(dex.cameraSettings().preferences()
                            .with(com.playerdex.data.CameraPreferences.Option.STYLE, "compact"));
                    camera.toggleViewfinder(client);
                    try {
                        var method = camera.getClass().getDeclaredMethod("perform", Minecraft.class, com.playerdex.camera.CameraAction.class);
                        method.setAccessible(true);
                        method.invoke(camera, client, com.playerdex.camera.CameraAction.MENU);
                    } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
                });
                test.waitForScreen(com.playerdex.camera.CameraMenuScreen.class);
                for (String tab : List.of("Photo", "Camera", "Scene", "Subjects", "More")) {
                    if (!tab.equals("Photo")) test.clickScreenButton("playerdex.camera.page." + tab);
                    test.waitTicks(5);
                    test.takeScreenshot(TestScreenshotOptions.of("phase71-menu-" + tab + "-gui-" + scale).disableCounterPrefix());
                }
                test.clickScreenButton("gui.done");
            }
        } finally {
            test.runOnClient(client -> {
                com.playerdex.screen.BookStatsGameTest.setScale(client, oldScale);
                camera.close(client);
            });
        }
    }

    private static void verifyPhotoViews(ClientGameTestContext test, DexStore dex) {
        try {
            var directory = test.computeOnClient(client -> client.gameDirectory.toPath());
            var folder = java.nio.file.Files.createTempDirectory(directory, "view-test-");
            var photos = new com.playerdex.data.PhotoStore(folder, dex);
            var owner = UUID.randomUUID();
            java.nio.file.Files.createDirectories(folder.resolve(owner.toString()));
            var image = new java.awt.image.BufferedImage(48, 32, java.awt.image.BufferedImage.TYPE_INT_RGB);
            int pictures = Boolean.getBoolean("playerdex.test.stress") ? 512 : 28;
            for (int i = 0; i < pictures; i++) javax.imageio.ImageIO.write(image, "PNG", photos.path(owner, i + ".png").toFile());
            var cache = new com.playerdex.screen.PhotoTextures(photos);
            try {
                for (int i = 0; i < pictures; i++) {
                    String filename = i + ".png";
                    test.waitFor(client -> {
                        var graphics = new net.minecraft.client.gui.GuiGraphicsExtractor(client, client.gameRenderer.gameRenderState().guiRenderState, 0, 0);
                        return cache.draw(graphics, owner, filename, 0, 0, 8, 8) && photoTextureCount(client) <= 24;
                    });
                }
            } finally { test.runOnClient(client -> cache.close()); }
            test.waitFor(client -> photoTextureCount(client) == 0);
            System.out.println("PlayerDex verified " + pictures + " PNG decodes, asynchronous preview eviction and no retained photo textures");
        } catch (java.io.IOException ex) { throw new AssertionError(ex); }
    }

    private static long photoTextureCount(Minecraft client) {
        try {
            var field = client.getTextureManager().getClass().getDeclaredField("byPath");
            field.setAccessible(true);
            return ((Map<?, ?>) field.get(client.getTextureManager())).keySet().stream()
                    .filter(key -> key.toString().startsWith("playerdex:photo/")).count();
        } catch (ReflectiveOperationException ex) { throw new AssertionError(ex); }
    }

    private static void spawn(Minecraft client, UUID id, String name, double x, double z, int entityId) {
        var profile = new GameProfile(id, name);
        var player = new RemotePlayer(client.level, profile);
        player.setId(entityId);
        player.snapTo(x, 110, z, 180, 0);
        player.setYBodyRot(180);
        player.setYHeadRot(180);
        var info = new PlayerInfo(profile, false);
        try {
            var lookup = PlayerInfo.class.getDeclaredField("skinLookup");
            lookup.setAccessible(true);
            lookup.set(info, (Supplier<PlayerSkin>) () -> DefaultPlayerSkin.get(id));
            var field = ClientPacketListener.class.getDeclaredField("playerInfoMap");
            field.setAccessible(true);
            @SuppressWarnings("unchecked")
            var players = (Map<UUID, PlayerInfo>) field.get(client.getConnection());
            players.put(id, info);
            client.level.addEntity(player);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static void waitRealTime(ClientGameTestContext test, long milliseconds) {
        long finish = System.nanoTime() + milliseconds * 1_000_000;
        test.waitFor(client -> System.nanoTime() >= finish, 600);
    }
}
