package com.playerdex.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.playerdex.data.AchievementLog;
import com.playerdex.data.DexEntry;
import com.playerdex.data.DexStore;
import com.playerdex.data.PhotoStore;
import com.playerdex.tracking.EncounterTracker;
import com.terraformersmc.modmenu.api.ModMenuApi;
import com.terraformersmc.modmenu.gui.ModsScreen;
import com.terraformersmc.modmenu.gui.widget.ModListWidget;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import org.lwjgl.glfw.GLFW;

import java.nio.file.Files;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

public final class BookStatsGameTest implements FabricClientGameTest {
    private static final String STATS_KEY = "playerdex.profile.bookmark";

    @Override
    public void runTest(ClientGameTestContext context) {
        if (Boolean.getBoolean("playerdex.test.tour.real")) return;
        context.waitForScreen(TitleScreen.class);
        var title = context.computeOnClient(client -> client.gui.screen());
        int originalScale = context.computeOnClient(client -> client.options.guiScale().get());
        try {
            assertKeyDefaults(context);
            verifyTourImageWriters(context);
            for (int scale : List.of(1, 2)) {
                context.runOnClient(client -> setScale(client, scale));
                checkSpread(context, scale);
            }
            context.runOnClient(client -> setScale(client, 1));
            var disposable = context.computeOnClient(client -> DexStore.load(client.gameDirectory.toPath()
                    .resolve("data-confirmation-fixture/dex.json")));
            var uuid = UUID.fromString("a1b04a4a-3b1e-4d13-b4c5-1f61436455b0");
            disposable.put(new DexEntry(uuid, "CancelFixture", 1, 1, 1, "unknown", List.of()));
            context.setScreen(() -> new DataScreen(title, disposable));
            context.waitForScreen(DataScreen.class);
            context.clickScreenButton("playerdex.data.reset");
            context.waitForScreen(SafeConfirmation.class);
            context.runOnClient(client -> {
                var screen = client.gui.screen();
                if (!(screen.getFocused() instanceof Button button)
                        || !button.getMessage().equals(Component.translatable("gui.cancel")))
                    throw new AssertionError("The destructive dialog did not focus Cancel");
                screen.keyPressed(new KeyEvent(GLFW.GLFW_KEY_ESCAPE, 0, 0));
                if (disposable.get(uuid) == null) throw new AssertionError("Cancel changed the collection");
            });
            context.waitForScreen(DataScreen.class);
            context.setScreen(this::editorBook);
            context.waitForScreen(DexBookScreen.class);
            context.clickScreenButton("playerdex.rarity.set");
            context.waitForScreen(EditorScreen.class);
            context.clickScreenButton("playerdex.rarity.export");
            context.waitFor(client -> fixtureContains("rarity_list_export.json", "tagDefinitions"));
            context.clickScreenButton("playerdex.editor.tags");
            saveScreenshot(context, "editor-tags");
            if (!FabricLoader.getInstance().isModLoaded("modmenu")) return;
            ModMenuCheck.run(context, title);
        } finally {
            context.runOnClient(client -> setScale(client, originalScale));
            context.setScreen(() -> title);
            context.waitForScreen(TitleScreen.class);
        }
    }

    // Keep optional Mod Menu classes out of the test loaded when Mod Menu is absent.
    private static final class ModMenuCheck {
        private static void run(ClientGameTestContext context, Screen title) {
            context.setScreen(() -> FabricLoader.getInstance().getEntrypointContainers("modmenu", ModMenuApi.class)
                    .stream().filter(entry -> entry.getProvider().getMetadata().getId().equals("playerdex"))
                    .findFirst().orElseThrow(() -> new AssertionError("PlayerDex has no Mod Menu entry point"))
                    .getEntrypoint().getModConfigScreenFactory().create(title));
            context.waitForScreen(DexSettingsScreen.class);

            context.setScreen(() -> new ModsScreen(title));
            context.waitForScreen(ModsScreen.class);
            context.runOnClient(client -> {
                var list = client.gui.screen().children().stream()
                        .filter(ModListWidget.class::isInstance)
                        .map(ModListWidget.class::cast)
                        .findFirst().orElseThrow();
                var entry = list.children().stream()
                        .filter(row -> row.getMod().getId().equals("playerdex"))
                        .findFirst().orElseThrow();
                list.setSelected(entry);
                if (!"https://github.com/pil4code/PlayerDex/issues".equals(entry.getMod().getIssueTracker())) {
                    throw new AssertionError("Mod Menu has the wrong PlayerDex issue tracker");
                }
            });
            saveScreenshot(context, "mod-menu-issues");
            context.clickScreenButton("modmenu.issues");
            context.waitForScreen(ConfirmLinkScreen.class);
            saveScreenshot(context, "mod-menu-issues-confirm");
        }
    }

    public static void setScale(net.minecraft.client.Minecraft client, int scale) {
        client.options.guiScale().set(scale);
        client.resizeGui();
    }

    private static void verifyTourImageWriters(ClientGameTestContext context) {
        var folder = context.computeOnClient(client -> client.gameDirectory.toPath().resolve("image-encoder-fixture"));
        try (var image = new com.mojang.blaze3d.platform.NativeImage(16, 16, false)) {
            Files.createDirectories(folder);
            image.fillRect(0, 0, 16, 16, 0xFF2D7946);
            for (boolean lossless : List.of(true, false)) {
                var path = folder.resolve(lossless ? "frame.png" : "frame.jpg");
                TourImages.write(image, path, lossless);
                var output = javax.imageio.ImageIO.read(path.toFile());
                if (output == null || output.getWidth() != 16 || output.getHeight() != 16)
                    throw new AssertionError("Invalid screenshot dimensions");
                var pixel = new java.awt.Color(output.getRGB(8, 8));
                int tolerance = lossless ? 0 : 5;
                if (Math.abs(pixel.getRed() - 0x2D) > tolerance || Math.abs(pixel.getGreen() - 0x79) > tolerance
                        || Math.abs(pixel.getBlue() - 0x46) > tolerance) throw new AssertionError("Incorrect screenshot colors");
            }
        } catch (java.io.IOException failure) { throw new AssertionError(failure); }
    }

    private void checkSpread(ClientGameTestContext context, int scale) {
        String suffix = "-gui-" + scale;
        context.setScreen(this::bookWithSampleEntries);
        context.waitForScreen(DexBookScreen.class);
        context.waitFor(client -> cachedBookTextures(client) == 1 && selectedSkinIsCached(client));
        saveScreenshot(context, "phase71-dex" + suffix);
        assertInsidePages(context);
        context.runOnClient(client -> {
            if (client.gui.screen().children().stream().anyMatch(child -> child instanceof Button button
                    && button.getMessage().getString().equals(Component.translatable("playerdex.rarity.set").getString())))
                throw new AssertionError("Default Book exposes a rarity editor");
            if (com.playerdex.PlayerDexClient.skinFetch().progress().state() != com.playerdex.skin.SkinFetchQueue.State.IDLE)
                throw new AssertionError("Skin lookup started before the button");
        });
        context.clickScreenButton("playerdex.ribbon.recent");
        context.waitTicks(5);
        saveScreenshot(context, "phase71-ribbons" + suffix);
        context.runOnClient(client -> {
            var screen = (DexBookScreen) client.gui.screen();
            try {
                var holder = DexBookScreen.class.getDeclaredField("ribbons");
                holder.setAccessible(true);
                var rail = (BookRibbons) holder.get(screen);
                var layout = BookLayout.fit(screen.width, screen.height);
                var right = layout.right();
                var left = layout.left();
                var mouse = new net.minecraft.client.input.MouseButtonInfo(GLFW.GLFW_MOUSE_BUTTON_LEFT, 0);
                var panelField = BookRibbons.class.getDeclaredField("panel");
                panelField.setAccessible(true);
                var panel = (BookLayout.Rect) panelField.get(rail);
                var inside = new net.minecraft.client.input.MouseButtonEvent(panel.x() + 1, panel.y() + 1, mouse);
                if (!screen.mouseClicked(inside, false) || !rail.modal()) throw new AssertionError("Ribbon panel click leaked");
                var outside = new net.minecraft.client.input.MouseButtonEvent(right.x() + 1, right.y() + 1, mouse);
                if (!screen.mouseClicked(outside, false) || rail.modal()) throw new AssertionError("Outside click was not consumed");
            } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
        });

        context.clickScreenButton("playerdex.ui.gallery");
        context.waitForScreen(GlobalGalleryScreen.class);
        context.waitFor(client -> photoTextures(client) > 0);
        saveScreenshot(context, "phase71-gallery" + suffix);
        assertInsidePages(context);
        context.clickScreenButton("IslandVisitor");
        context.waitForScreen(PhotoGalleryScreen.class);
        context.waitFor(client -> photoTextures(client) == 1);
        saveScreenshot(context, "phase71-viewer" + suffix);
        assertInsidePages(context);
        context.clickScreenButton("gui.back");
        context.waitForScreen(GlobalGalleryScreen.class);
        context.clickScreenButton(STATS_KEY);
        context.waitForScreen(ProfileScreen.class);
        saveScreenshot(context, "profile" + suffix);
        assertInsidePages(context);
        context.clickScreenButton("playerdex.ui.awards");
        context.waitForScreen(AchievementScreen.class);
        saveScreenshot(context, "achievements" + suffix);
        assertInsidePages(context);
        context.clickScreenButton("screen.playerdex.settings");
        context.waitForScreen(DexSettingsScreen.class);
        if (scale == 1) changeViewfinderKey(context);
        checkUiEffectsToggle(context);
        saveScreenshot(context, "phase71-settings" + suffix);
        assertInsidePages(context);
    }

    private static void assertInsidePages(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var screen = client.gui.screen();
            var bounds = BookLayout.fit(screen.width, screen.height);
            for (var child : screen.children()) {
                if (!(child instanceof net.minecraft.client.gui.components.AbstractWidget widget) || !widget.visible) continue;
                var item = new BookLayout.Rect(widget.getX(), widget.getY(), widget.getWidth(), widget.getHeight());
                if (widget instanceof CameraShortcut) {
                    if (!new BookLayout.Rect(0, 0, screen.width, screen.height).contains(item) || bounds.cover().overlaps(item))
                        throw new AssertionError("Camera shortcut must stay on-screen outside the cover: " + item);
                    continue;
                }
                if (widget.getY() < bounds.cover().y() || widget.getX() < bounds.left().x()
                        || widget.getX() >= bounds.cover().right() - 1) continue; // Tabs and ribbons.
                if (!bounds.left().contains(item) && !bounds.right().contains(item))
                    throw new AssertionError("Widget outside its page: " + widget.getMessage().getString() + " " + item + " in " + bounds);
                if (bounds.spine().overlaps(item)) throw new AssertionError("Spine overlaps widget: " + item);
            }
        });
    }

    private static void assertKeyDefaults(ClientGameTestContext context) {
        context.runOnClient(client -> {
            var vanilla = new java.util.HashSet<InputConstants.Key>();
            var defaults = new java.util.HashSet<InputConstants.Key>();
            for (var binding : client.options.keyMappings)
                if (!binding.getName().startsWith("key.playerdex.")) vanilla.add(binding.getDefaultKey());
            for (var binding : client.options.keyMappings) {
                if (!binding.getName().startsWith("key.playerdex.") || binding.getDefaultKey().equals(InputConstants.UNKNOWN)) continue;
                if (!defaults.add(binding.getDefaultKey()) || vanilla.contains(binding.getDefaultKey()))
                    throw new AssertionError("Default key conflicts: " + binding.getName());
            }
            if (defaults.size() != 4) throw new AssertionError("Expected four assigned PlayerDex defaults");
        });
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
                    com.playerdex.data.PhotoAspect.WIDE, image,
                    new com.playerdex.data.PhotoPaper.Region(8, 8, 904, 482), com.playerdex.data.PhotoQuality.HIGH);
            store.rarityList().reload();
        } catch (java.io.IOException e) {
            throw new AssertionError(e);
        }
        return new DexBookScreen(store, tracker, new PhotoStore(directory.resolve("photos"), store),
                AchievementLog.load(directory.resolve("achievements.json")));
    }
}
