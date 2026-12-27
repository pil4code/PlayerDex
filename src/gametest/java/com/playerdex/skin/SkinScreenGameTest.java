package com.playerdex.skin;

import com.mojang.blaze3d.platform.InputConstants;
import com.playerdex.PlayerDexClient;
import com.playerdex.UiText;
import com.playerdex.data.DexEntry;
import com.playerdex.data.DexStore;
import com.playerdex.screen.BookStatsGameTest;
import com.playerdex.screen.DexSettingsScreen;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.ConfirmScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;

import java.nio.file.Files;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;

public final class SkinScreenGameTest implements FabricClientGameTest {
    @Override public void runTest(ClientGameTestContext test) {
        if (Boolean.getBoolean("playerdex.test.tour.real")) return;
        test.waitForScreen(TitleScreen.class);
        var title = test.computeOnClient(client -> client.gui.screen());
        int scale = test.computeOnClient(client -> client.options.guiScale().get());
        try {
            var root = test.computeOnClient(client -> client.gameDirectory.toPath());
            var dex = DexStore.load(Files.createTempDirectory(root, "skin-screen-").resolve("dex.json"));
            dex.put(new DexEntry(UUID.randomUUID(), "TourFixture", 1, 1, 1, "unknown", List.of()));
            var entered = new CountDownLatch(1);
            var release = new CountDownLatch(1);
            var queue = new SkinFetchQueue(dex, new SkinDisk(dex), id -> {
                entered.countDown();
                release.await();
                return null;
            }, Duration.ofMillis(5), Duration.ZERO, Duration.ZERO, System::currentTimeMillis);
            var original = swap(queue);
            try {
                var settings = test.computeOnClient(client -> PlayerDexClient.settings(title, dex));
                test.runOnClient(client -> BookStatsGameTest.setScale(client, 1));
                test.setScreen(() -> settings);
                test.waitForScreen(DexSettingsScreen.class);
                clickAutomatic(test);
                test.waitForScreen(ConfirmScreen.class);
                test.clickScreenButton("gui.cancel");
                test.waitForScreen(DexSettingsScreen.class);
                if (dex.skinFetchPreferences().automatic() || !dex.skinFetchPreferences().needsConsent())
                    throw new AssertionError("Cancel should leave auto-fetch unapproved");
                clickAutomatic(test);
                test.waitForScreen(ConfirmScreen.class);
                test.clickScreenButton("playerdex.skin.enable");
                test.waitForScreen(DexSettingsScreen.class);
                if (!dex.skinFetchPreferences().automatic() || dex.skinFetchPreferences().needsConsent())
                    throw new AssertionError("Enable records consent");
                clickAutomatic(test);
                if (dex.skinFetchPreferences().automatic() || dex.skinFetchPreferences().needsConsent())
                    throw new AssertionError("Turning off should retain consent");
                test.clickScreenButton("playerdex.skin.now");
                test.waitFor(client -> entered.getCount() == 0);
                test.runOnClient(client -> settings.onClose());
                test.waitForScreen(TitleScreen.class);
                if (!queue.progress().running()) throw new AssertionError("Closing Settings stopped the fake lookup");
                release.countDown();
                test.waitFor(client -> queue.progress().state() == SkinFetchQueue.State.DONE);
            } finally {
                release.countDown();
                queue.shutdown();
                swap(original);
            }
        } catch (java.io.IOException failure) {
            throw new AssertionError(failure);
        } finally {
            test.runOnClient(client -> BookStatsGameTest.setScale(client, scale));
            test.setScreen(() -> title);
        }
    }

    private static void clickAutomatic(ClientGameTestContext test) {
        test.runOnClient(client -> client.gui.screen().children().stream()
                .filter(Button.class::isInstance).map(Button.class::cast)
                .filter(button -> button.getMessage().getString().startsWith(UiText.get("playerdex.skin.auto")))
                .findFirst().orElseThrow().onPress(new KeyEvent(InputConstants.KEY_RETURN, 0, 0)));
    }

    private static SkinFetchQueue swap(SkinFetchQueue replacement) {
        try {
            var instance = PlayerDexClient.class.getDeclaredField("instance");
            instance.setAccessible(true);
            var queue = PlayerDexClient.class.getDeclaredField("skinFetch");
            queue.setAccessible(true);
            Object client = instance.get(null);
            var old = (SkinFetchQueue) queue.get(client);
            queue.set(client, replacement);
            return old;
        } catch (ReflectiveOperationException failure) {
            throw new AssertionError(failure);
        }
    }
}
