package com.playerdex.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.playerdex.data.DexEntry;
import com.playerdex.data.DexStore;
import com.playerdex.skin.SkinDisk;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.UUID;

final class SkinTextures implements AutoCloseable {
    private static final int LIMIT = 16;
    private final DexStore dex;
    private final SkinDisk disk;
    private final LinkedHashMap<Key, PlayerSkin> loaded = new LinkedHashMap<>(16, 0.75f, true);
    private final LinkedHashMap<Key, Boolean> missing = new LinkedHashMap<>(32, 0.75f, true);
    private final HashSet<Key> loading = new HashSet<>();
    private long generation;
    private final String prefix = "skin/" + UUID.randomUUID() + "/";

    SkinTextures(DexStore dex, SkinDisk disk) { this.dex = dex; this.disk = disk; }

    PlayerSkin get(Minecraft client, DexEntry entry) {
        var facts = entry.identity();
        if (facts.skinTexture() == null) return null;
        var key = new Key(entry.uuid(), facts.skinSavedAt());
        PlayerSkin skin = loaded.get(key);
        if (skin != null || missing.containsKey(key) || !loading.add(key)) return skin;
        long requestGeneration = generation;
        java.util.concurrent.CompletableFuture.supplyAsync(() -> {
            try { return disk.read(entry.uuid(), facts.skinSlim()); }
            catch (IOException | RuntimeException failure) { return null; }
        }).thenAccept(pixels -> client.execute(() -> {
            if (requestGeneration != generation) return;
            loading.remove(key);
            var current = dex.get(key.uuid());
            if (current == null || current.identity().skinSavedAt() != key.savedAt()) return;
            if (pixels == null) {
                missing.put(key, true);
                if (missing.size() > 64) missing.pollFirstEntry();
                return;
            }
            register(client, key, pixels);
        }));
        return null;
    }

    PlayerSkin preview(Minecraft client, UUID id, SkinDisk.Pixels pixels) {
        var key = new Key(id, -1);
        if (!loaded.containsKey(key)) register(client, key, pixels);
        return loaded.get(key);
    }

    private void register(Minecraft client, Key key, SkinDisk.Pixels pixels) {
        var image = new NativeImage(64, 64, false);
        try {
            for (int y = 0; y < 64; y++)
                for (int x = 0; x < 64; x++) image.setPixel(x, y, pixels.argb()[y * 64 + x]);
            var id = Identifier.fromNamespaceAndPath("playerdex", prefix + key.uuid() + "/" + key.savedAt());
            client.getTextureManager().register(id, new DynamicTexture(id::toString, image));
            var body = new ClientAsset.ResourceTexture(id, id);
            loaded.put(key, PlayerSkin.insecure(body, null, null, pixels.slim() ? PlayerModelType.SLIM : PlayerModelType.WIDE));
        } catch (RuntimeException failure) {
            image.close();
            return;
        }
        if (loaded.size() > LIMIT) {
            var first = loaded.pollFirstEntry();
            client.getTextureManager().release(first.getValue().body().texturePath());
        }
    }

    @Override public void close() {
        generation++;
        var client = Minecraft.getInstance();
        loaded.values().forEach(skin -> client.getTextureManager().release(skin.body().texturePath()));
        loaded.clear();
        missing.clear();
        loading.clear();
    }

    private record Key(UUID uuid, long savedAt) {}
}
