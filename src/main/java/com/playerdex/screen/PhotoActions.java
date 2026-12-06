package com.playerdex.screen;

import com.playerdex.data.PhotoExport;
import com.playerdex.data.PhotoStore;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import org.lwjgl.glfw.GLFWNativeWin32;
import org.lwjgl.system.Platform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.util.UUID;
import java.util.function.Consumer;

/** Runs the same local photo actions for the Book and camera playback. */
public final class PhotoActions {
    private static final Logger LOGGER = LoggerFactory.getLogger("PlayerDex");

    private PhotoActions() {
    }

    public static void run(Minecraft client, PhotoStore photos, UUID owner, String filename, Action action,
                           Consumer<Component> feedback) {
        var source = photos.path(owner, filename);
        var metadata = photos.metadata(owner, filename);
        long timestamp = metadata == null ? System.currentTimeMillis() : metadata.timestamp();
        var gameDirectory = client.gameDirectory.toPath();
        long window = action == Action.COPY && Platform.get() == Platform.WINDOWS
                ? GLFWNativeWin32.glfwGetWin32Window(client.getWindow().handle()) : 0;
        Util.ioPool().execute(() -> {
            Component result;
            try {
                if (action == Action.COPY) {
                    PhotoExport.copy(source, window);
                    result = Component.translatable("playerdex.photo.copied");
                } else {
                    PhotoExport.save(source, gameDirectory, timestamp);
                    result = Component.translatable("playerdex.photo.saved");
                }
            } catch (NoSuchFileException missing) {
                result = Component.translatable("playerdex.photo.unavailable");
            } catch (IOException | RuntimeException | LinkageError failure) {
                LOGGER.warn("Could not {} PlayerDex photo {}", action, filename, failure);
                result = Component.translatable(action == Action.COPY
                        ? "playerdex.photo.copy_failed" : "playerdex.photo.save_failed");
            }
            Component message = result;
            client.execute(() -> feedback.accept(message));
        });
    }

    public enum Action {
        COPY("copy"),
        SAVE("save");

        private final String key;

        Action(String key) {
            this.key = key;
        }

        public Component label() {
            return Component.translatable("playerdex.photo." + key);
        }

        public Component pending() {
            return Component.translatable("playerdex.photo." + key + "_pending");
        }
    }
}
