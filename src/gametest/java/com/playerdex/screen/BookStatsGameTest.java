package com.playerdex.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.playerdex.data.AchievementLog;
import com.playerdex.data.DexEntry;
import com.playerdex.data.DexStore;
import com.playerdex.data.PhotoStore;
import com.playerdex.tracking.EncounterTracker;
import com.terraformersmc.modmenu.api.ModMenuApi;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class BookStatsGameTest implements FabricClientGameTest {
    private static final String STATS_KEY = "screen.playerdex.stats";

    @Override
    public void runTest(ClientGameTestContext context) {
        context.waitForScreen(TitleScreen.class);
        var title = context.computeOnClient(client -> client.gui.screen());
        try {
            // Open the real book from the title screen so the client never grabs the mouse.
            context.setScreen(this::bookWithSampleEntries);
            context.waitForScreen(DexBookScreen.class);
            context.runOnClient(client -> {
                var row = client.gui.screen().children().stream()
                        .filter(net.minecraft.client.gui.components.AbstractButton.class::isInstance)
                        .map(net.minecraft.client.gui.components.AbstractButton.class::cast)
                        .filter(button -> button.getMessage().getString().equals("IslandVisitor"))
                        .findFirst().orElseThrow();
                row.onPress(new KeyEvent(GLFW.GLFW_KEY_ENTER, 0, 0));
            });
            context.waitFor(client -> cachedBookTextures(client) == 1 && selectedSkinIsCached(client));
            saveScreenshot(context, "playerdex-cached-skin");
            context.runOnClient(client -> {
                if (client.gui.screen().children().stream().anyMatch(child -> child instanceof Button button
                        && button.getMessage().getString().equals(Component.translatable("playerdex.rarity.set").getString())))
                    throw new AssertionError("Default Book exposes a rarity editor");
                if (com.playerdex.PlayerDexClient.skinFetch().progress().state() != com.playerdex.skin.SkinFetchQueue.State.IDLE)
                    throw new AssertionError("Skin lookup started before the button");
            });
            context.clickScreenButton("playerdex.ribbon.rarity");
            context.waitTicks(5);
            saveScreenshot(context, "playerdex-ribbons");
            context.clickScreenButton("gui.done");
            context.clickScreenButton("playerdex.ui.gallery");
            context.waitForScreen(GlobalGalleryScreen.class);
            context.waitFor(client -> photoTextures(client) > 0);
            saveScreenshot(context, "playerdex-global-gallery");
            context.clickScreenButton("IslandVisitor");
            context.waitForScreen(PhotoGalleryScreen.class);
            context.waitFor(client -> photoTextures(client) == 1);
            saveScreenshot(context, "playerdex-photo-viewer");
            context.clickScreenButton("gui.back");
            context.waitForScreen(GlobalGalleryScreen.class);
            context.clickScreenButton("playerdex.ui.dex");
            context.waitForScreen(DexBookScreen.class);
            saveScreenshot(context, "playerdex-book");
            context.clickScreenButton("playerdex.gallery.player_button");
            context.waitForScreen(PhotoGalleryScreen.class);
            context.waitFor(client -> cachedBookTextures(client) == 0);
            context.clickScreenButton("gui.back");
            context.waitForScreen(DexBookScreen.class);
            context.clickScreenButton(STATS_KEY);
            context.waitForScreen(DexOverviewScreen.class);
            context.waitFor(client -> client.gui.screen() instanceof DexOverviewScreen overview
                    && overview.children().stream().anyMatch(child -> child instanceof Button button
                            && !button.active && button.getMessage().getString()
                                    .equals(Component.translatable(STATS_KEY).getString())));
            context.waitTicks(10);
            saveScreenshot(context, "playerdex-book-stats");
            context.clickScreenButton("gui.back");
            context.waitForScreen(DexBookScreen.class);
            context.clickScreenButton("screen.playerdex.settings");
            context.waitForScreen(DexSettingsScreen.class);
            changeViewfinderKey(context);
            checkUiEffectsToggle(context);
            toggleAndRestore(context, "PlayerDex zoom: On", "PlayerDex zoom: Off");
            context.clickScreenButton("Style: Full body");
            context.clickScreenButton("Style: Compact");
            context.clickScreenButton("Style: Minimal");
            toggleAndRestore(context, "Thirds grid: Off", "Thirds grid: On");
            context.waitTicks(10);
            saveScreenshot(context, "playerdex-book-settings");
            context.setScreen(this::editorBook);
            context.waitForScreen(DexBookScreen.class);
            context.clickScreenButton("playerdex.rarity.set");
            context.waitFor(client -> fixtureContains("rarity_list.json", "\"tier\": \"COMMON\""));
            context.clickScreenButton("screen.playerdex.settings");
            context.waitForScreen(DexSettingsScreen.class);
            context.clickScreenButton("playerdex.rarity.list");
            context.waitForScreen(RaritySettingsScreen.class);
            context.clickScreenButton("playerdex.rarity.export");
            context.waitFor(client -> fixtureContains("rarity_list_export.json", "\"nameLength\""));
            if (!FabricLoader.getInstance().isModLoaded("modmenu")) return;
            context.setScreen(() -> FabricLoader.getInstance().getEntrypointContainers("modmenu", ModMenuApi.class)
                    .stream().filter(entry -> entry.getProvider().getMetadata().getId().equals("playerdex"))
                    .findFirst().orElseThrow(() -> new AssertionError("PlayerDex has no Mod Menu entry point"))
                    .getEntrypoint().getModConfigScreenFactory().create(title));
            context.waitForScreen(DexSettingsScreen.class);
        } finally {
            context.setScreen(() -> title);
            context.waitForScreen(TitleScreen.class);
        }
    }

    private static boolean selectedSkinIsCached(net.minecraft.client.Minecraft client) {
        try {
            var field = DexBookScreen.class.getDeclaredField("usingDefaultSkin");
            field.setAccessible(true);
            return client.gui.screen() instanceof DexBookScreen book && !field.getBoolean(book);
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static long cachedBookTextures(net.minecraft.client.Minecraft client) { return textures(client, "skin"); }
    private static long photoTextures(net.minecraft.client.Minecraft client) { return textures(client, "photo"); }

    private static long textures(net.minecraft.client.Minecraft client, String category) {
        try {
            var field = client.getTextureManager().getClass().getDeclaredField("byPath");
            field.setAccessible(true);
            return ((java.util.Map<?, ?>) field.get(client.getTextureManager())).keySet().stream()
                    .filter(key -> key.toString().startsWith("playerdex:" + category + "/")).count();
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }

    private static void saveScreenshot(ClientGameTestContext context, String name) {
        var screenshot = context.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
        if (!Files.isRegularFile(screenshot)) {
            throw new AssertionError("The PlayerDex screenshot was not saved: " + screenshot);
        }
    }

    private static void toggleAndRestore(ClientGameTestContext context, String before, String after) {
        if (!context.tryClickScreenButton(before)) {
            context.clickScreenButton(after);
            context.clickScreenButton(before);
        } else {
            context.clickScreenButton(after);
        }
    }

    private static void checkUiEffectsToggle(ClientGameTestContext context) {
        String on = "screen.playerdex.effects.on";
        String off = "screen.playerdex.effects.off";
        if (context.tryClickScreenButton(on)) {
            context.clickScreenButton(off);
        } else {
            context.clickScreenButton(off);
            context.clickScreenButton(on);
        }
    }

    private static void changeViewfinderKey(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var settings = (DexSettingsScreen) client.gui.screen();
            var key = KeyMapping.get("key.playerdex.viewfinder");
            var original = KeyMappingHelper.getBoundKeyOf(key);
            var temporary = InputConstants.Type.KEYSYM.getOrCreate(GLFW.GLFW_KEY_F7);
            try {
                // Select the widget in the viewfinder row, then send an in-game
                // key event to the settings screen without touching the desktop.
                String label = key.getTranslatedKeyMessage().getString();
                var changeViewfinder = settings.children().stream().filter(Button.class::isInstance)
                        .map(Button.class::cast).filter(button -> button.getMessage().getString().equals(label))
                        .findFirst().orElseThrow(() -> new AssertionError("The viewfinder key button is missing"));
                changeViewfinder.onPress(new KeyEvent(GLFW.GLFW_KEY_ENTER, 0, 0));
                settings.keyPressed(new KeyEvent(GLFW.GLFW_KEY_F7, 0, 0));
                if (!temporary.equals(KeyMappingHelper.getBoundKeyOf(key))) {
                    throw new AssertionError("The PlayerDex settings screen did not save the new key");
                }
            } finally {
                key.setKey(original);
                KeyMapping.resetMapping();
                client.options.save();
            }
        });
    }

    private static boolean fixtureContains(String file, String text) {
        var path = FabricLoader.getInstance().getConfigDir().resolve("playerdex-editor-fixture").resolve(file);
        try { return Files.exists(path) && Files.readString(path).contains(text); }
        catch (java.io.IOException race) { return false; }
    }

    private DexBookScreen editorBook() {
        var directory = FabricLoader.getInstance().getConfigDir().resolve("playerdex-editor-fixture");
        var path = directory.resolve("dex.json");
        try {
            Files.createDirectories(directory);
            Files.writeString(directory.resolve("rarity_list.json"), "{\"players\":[]}");
            Files.writeString(directory.resolve("rarity_list_export.json"), "{}");
            Files.writeString(path, "{\"formatVersion\":6,\"editorMode\":true,\"entries\":{}}");
            var store = DexStore.load(path);
            store.rarityList().reload();
            store.put(new DexEntry(UUID.fromString("9f6f314c-dfe9-41a3-8010-606a79969c45"), "Ivy", 1, 1, 1, "unknown", List.of()));
            return new DexBookScreen(store, new EncounterTracker(store), new PhotoStore(directory.resolve("photos"), store),
                    AchievementLog.load(directory.resolve("achievements.json")));
        } catch (java.io.IOException failure) { throw new AssertionError(failure); }
    }

    private DexBookScreen bookWithSampleEntries() {
        var directory = FabricLoader.getInstance().getConfigDir().resolve("playerdex-test-fixture");
        var store = DexStore.load(directory.resolve("dex.json"));
        long first = Instant.parse("2026-11-01T12:00:00Z").toEpochMilli();
        long last = Instant.parse("2026-11-20T12:00:00Z").toEpochMilli();
        store.put(new DexEntry(UUID.fromString("98ea54c8-c81a-4b75-8dd3-22bdf47db0df"), "HubRegular",
                first, last, 12, "unknown", List.of()).withFavorite(true));
        store.put(new DexEntry(UUID.fromString("9f6f314c-dfe9-41a3-8010-606a79969c45"), "IslandVisitor",
                last, last, 1, "unknown", List.of()));
        var tracker = new EncounterTracker(store);
        UUID visitor = UUID.fromString("9f6f314c-dfe9-41a3-8010-606a79969c45");
        try {
            int[] pixels = new int[4096];
            java.util.Arrays.fill(pixels, 0xFFB58037);
            tracker.skinDisk().save(visitor, store.skinDeletionRevision(), "b".repeat(64), last,
                    new com.playerdex.skin.SkinDisk.Pixels(pixels, false), false);
            var photos = new PhotoStore(directory.resolve("photos"), store);
            var image = new java.awt.image.BufferedImage(920, 549, java.awt.image.BufferedImage.TYPE_INT_RGB);
            var graphics = image.createGraphics();
            try {
                graphics.setPaint(new java.awt.GradientPaint(0, 0, new java.awt.Color(0x95D6F0),
                        900, 445, new java.awt.Color(0xB58256)));
                graphics.fillRect(0, 0, image.getWidth(), image.getHeight());
                graphics.setColor(new java.awt.Color(0xFFF9EE));
                graphics.fillRect(0, 490, image.getWidth(), 59);
                graphics.setColor(new java.awt.Color(0x4A3D32));
                graphics.drawString("IslandVisitor", 20, 521);
            } finally { graphics.dispose(); }
            photos.add(List.of(new PhotoStore.Subject(visitor, "IslandVisitor")), last + 1, 2, false, 1,
                    com.playerdex.data.PhotoAspect.WIDE, image);
            store.rarityList().reload();
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        return new DexBookScreen(store, tracker, new PhotoStore(directory.resolve("photos"), store),
                AchievementLog.load(directory.resolve("achievements.json")));
    }
}
