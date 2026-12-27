package com.playerdex.screen;

import com.mojang.blaze3d.platform.InputConstants;
import com.playerdex.collection.FilterSet;
import com.playerdex.collection.GalleryQuery;
import com.playerdex.collection.ProfileStats;
import com.playerdex.data.AchievementLog;
import com.playerdex.data.DexStore;
import com.playerdex.data.PhotoStore;
import com.playerdex.tracking.EncounterTracker;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;

import java.nio.file.Path;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Locale;

public final class Phase9PerformanceTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext test) {
        var input = System.getProperty("playerdex.test.perf");
        if (input == null) return;
        test.waitForScreen(TitleScreen.class);
        var dex = DexStore.load(Path.of(input).resolve("dex.json"));
        var photos = new PhotoStore(dex.folder().resolve("photos"), dex);
        var awards = AchievementLog.load(dex.folder().resolve("achievements.json"));
        int players = dex.entries().size();
        int pictures = photos.all().size();
        if (players < 2400 || pictures < 56) throw new AssertionError("Performance snapshot has " + players + " entries and " + pictures + " photos");
        System.out.printf(Locale.ROOT, "PlayerDex perf fixture: %d entries, %d catalog photos%n", players, pictures);
        try {
            test.runOnClient(client -> {
                var parent = client.gui.screen();
                var tracker = new EncounterTracker(dex);
                var books = (java.util.function.Supplier<DexBookScreen>) () -> new DexBookScreen(dex, tracker, photos, awards, parent);
                sample("Book open", () -> client.setScreenAndShow(books.get()));
                var book = (DexBookScreen) client.gui.screen();
                var list = BookLayout.fit(book.width, book.height).body(false);
                sample("Dex page by wheel", new Runnable() {
                    private int direction = 1;
                    @Override public void run() { book.mouseScrolled(list.x() + 1, list.y() + 1, 0, direction *= -1); }
                });
                var filter = button(book, "playerdex.ribbon.photo");
                sample("Dex apply or clear has-photo filter", () -> filter.onPress(new KeyEvent(InputConstants.KEY_RETURN, 0, 0)));
                sample("Profile tab open", () -> client.setScreenAndShow(new ProfileScreen(book, dex, tracker, photos, awards)));
                sample("Gallery tab open", () -> client.setScreenAndShow(new GlobalGalleryScreen(book, dex, photos)));

                var catalog = GlobalGalleryScreen.GalleryCatalog.read(dex, photos);
                var filters = new FilterSet();
                long now = System.currentTimeMillis();
                var zone = ZoneId.systemDefault();
                sample("Gallery query uncached catalog", () -> {
                    var fresh = GlobalGalleryScreen.GalleryCatalog.read(dex, photos);
                    GalleryQuery.find(fresh.photos(), fresh.names(), "", filters, GalleryQuery.Sort.NEWEST, now, zone);
                });
                sample("Gallery query cached catalog", () ->
                    GalleryQuery.find(catalog.photos(), catalog.names(), "", filters, GalleryQuery.Sort.NEWEST, now, zone));
                sample("Profile stats synchronous", () -> ProfileStats.compute(dex, catalog.photos(), awards, now));
                client.setScreenAndShow(parent);
            });
            test.waitFor(client -> ProfileStats.available(dex, photos, awards) != null);
            test.runOnClient(client -> sample("Profile stats cached", () -> ProfileStats.available(dex, photos, awards)));
            if (Boolean.getBoolean("playerdex.test.stressStats")) stress(test, dex, photos, awards);
        } finally { test.runOnClient(client -> client.setScreenAndShow(new TitleScreen())); }
    }

    private static void stress(ClientGameTestContext test, DexStore source, PhotoStore photos, AchievementLog awards) {
        try (var data = com.playerdex.data.TourData.prepare(com.playerdex.data.TourData.Dataset.STRESS, source, photos, awards)) {
            if (data.dex.entries().size() != 5000 || data.photos.all().size() != 600)
                throw new AssertionError("Stress dataset did not contain 5,000 entries and 600 distinct photos");
            test.runOnClient(client -> {
                var previous = client.gui.screen();
                var book = new DexBookScreen(data.dex, data.tracker, data.photos, data.awards, previous);
                var gallery = new GlobalGalleryScreen(book, data.dex, data.photos);
                sample("Gallery open with 600 photos", () -> client.setScreenAndShow(gallery));
                var inside = BookLayout.fit(gallery.width, gallery.height).body(false);
                if (!gallery.mouseScrolled(inside.x(), inside.y(), 0, -1)
                        || !gallery.mouseScrolled(inside.x(), inside.y(), 0, 1))
                    throw new AssertionError("The Gallery did not consume page wheel input");
                var profile = new ProfileScreen(book, data.dex, data.tracker, data.photos, data.awards);
                var achievements = new AchievementScreen(book, data.dex, data.awards);
                var privacy = new DataScreen(book, data.dex);
                var viewer = book.photoGallery(data.photos.latest().owner(), data.photos.latest().filename());
                var screens = java.util.List.of(book, gallery, profile, achievements, privacy, viewer);
                for (int i = 0; i < 200; i++) client.setScreenAndShow(screens.get(i % screens.size()));
                client.setScreenAndShow(previous);
            });
            test.waitFor(client -> textureCount(client) == 0);
            System.out.println("PlayerDex released all gallery and skin textures after 200 screen opens");
            var shot = data.photos.latest();
            test.runOnClient(client -> {
                var book = new DexBookScreen(data.dex, data.tracker, data.photos, data.awards, client.gui.screen());
                client.setScreenAndShow(book.photoGallery(shot.owner(), shot.filename()));
            });
            test.waitFor(client -> textureCount(client) > 0);
            java.nio.file.Files.delete(data.photos.path(shot.owner(), shot.filename()));
            test.waitFor(client -> client.gui.screen() instanceof PhotoGalleryScreen && textureCount(client) == 0);
            test.runOnClient(client -> client.setScreenAndShow(new TitleScreen()));
            System.out.println("PlayerDex released the open viewer texture when its PNG disappeared");
        } catch (java.io.IOException failure) {
            throw new AssertionError(failure);
        }
    }

    private static long textureCount(net.minecraft.client.Minecraft client) {
        try {
            var field = client.getTextureManager().getClass().getDeclaredField("byPath");
            field.setAccessible(true);
            return ((java.util.Map<?, ?>) field.get(client.getTextureManager())).keySet().stream()
                    .filter(key -> key.toString().startsWith("playerdex:photo/")
                            || key.toString().startsWith("playerdex:skin/")).count();
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
    }

    private static AbstractButton button(DexBookScreen book, String key) {
        var label = com.playerdex.UiText.get(key);
        return book.children().stream().filter(AbstractButton.class::isInstance).map(AbstractButton.class::cast)
                .filter(b -> b.getMessage().getString().equals(label)).findFirst().orElseThrow(() -> new AssertionError("Missing " + key));
    }

    private static void sample(String title, Runnable work) {
        for (int i = 0; i < 12; i++) work.run();
        var times = new long[40];
        for (int i = 0; i < times.length; i++) {
            long start = System.nanoTime();
            work.run();
            times[i] = System.nanoTime() - start;
        }
        Arrays.sort(times);
        System.out.printf(Locale.ROOT, "PlayerDex perf %s median %.3f ms, p95 %.3f ms%n",
                title, (times[19] + times[20]) / 2_000_000.0, times[37] / 1_000_000.0);
    }
}
