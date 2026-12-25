package com.playerdex.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;
import com.playerdex.data.PhotoDisplayQuality;
import com.playerdex.data.PhotoPng;
import com.playerdex.data.PhotoStore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

import java.io.IOException;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.UUID;
import java.util.concurrent.Executors;

public final class PhotoTextures implements AutoCloseable {
    // A DynamicTexture retains its NativeImage as well as its GPU allocation.
    public static final long BUDGET_BYTES = 80L * 1024 * 1024;
    private static final int MAX_PREVIEWS = 24;
    private static final int MAX_PENDING = 12;
    private static final java.util.concurrent.ExecutorService DECODER = Executors.newFixedThreadPool(
            2, Thread.ofPlatform().daemon().name("PlayerDex photo decode ", 0).factory());
    private final PhotoStore photos;
    private final String namespace = UUID.randomUUID().toString();
    private final LinkedHashMap<Key, Texture> loaded = new LinkedHashMap<>(16, 0.75f, true);
    private final HashSet<Key> pending = new HashSet<>();
    private final java.util.LinkedHashSet<Key> missing = new java.util.LinkedHashSet<>();
    private PhotoDisplayQuality quality;
    private Key viewer;
    private volatile long generation;
    private long bytes;

    public PhotoTextures(PhotoStore photos) { this.photos = photos; }

    public boolean draw(GuiGraphicsExtractor graphics, UUID owner, String name, int x, int y, int width, int height) {
        return draw(graphics, owner, name, x, y, width, height, false);
    }

    public boolean thumbnail(GuiGraphicsExtractor g, PhotoStore.SavedPhoto shot, int x, int y, int w, int h) {
        return draw(g, shot.owner(), shot.filename(), x, y, w, h, false, shot.metadata());
    }

    public boolean draw(GuiGraphicsExtractor graphics, UUID owner, String name, int x, int y, int width, int height, boolean large) {
        return draw(graphics, owner, name, x, y, width, height, large, null);
    }

    private boolean draw(GuiGraphicsExtractor graphics, UUID owner, String name, int x, int y, int width, int height,
                         boolean large, com.playerdex.data.PhotoMetadata thumbnail) {
        if (width < 1 || height < 1) return false;
        var client = Minecraft.getInstance();
        var next = photos.displayQuality();
        if (quality != next) { close(); quality = next; }
        int scale = Math.max(1, client.getWindow().getWidth() / Math.max(1, graphics.guiWidth()));
        // Bucket preview sizes to avoid making a new texture on every resize pixel.
        int edge = quality.edge(large, Math.ceilDiv(Math.max(width, height) * scale, 64) * 64);
        var key = new Key(owner, name, edge, large, thumbnail == null ? 0 : (double) width / height);
        if (large && !key.equals(viewer)) {
            close();
            viewer = key;
        }
        var texture = loaded.get(key);
        if (texture == null) {
            if (pending.size() < MAX_PENDING && !missing.contains(key) && pending.add(key)) {
                long token = generation;
                DECODER.execute(() -> decode(client, key, token, thumbnail));
            }
            if (!missing.contains(key)) placeholder(graphics, x, y, width, height, 255);
            return false;
        }
        float factor = Math.min(width / (float) texture.width(), height / (float) texture.height());
        int w = Math.max(1, Math.round(texture.width() * factor));
        int h = Math.max(1, Math.round(texture.height() * factor));
        int fittedX = x + (width - w) / 2;
        int fittedY = y + (height - h) / 2;
        graphics.blit(texture.view(), RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR),
                fittedX, fittedY, fittedX + w, fittedY + h, 0, 1, 0, 1);
        if (photos.uiEffects()) {
            long age = System.nanoTime() - texture.loadedAt();
            if (age < 180_000_000) {
                int alpha = (int) (255 - age * 255 / 180_000_000);
                placeholder(graphics, fittedX, fittedY, w, h, alpha);
            }
        }
        return true;
    }

    /** Height of a loaded photo after it is fitted into the given area. */
    int fittedHeight(UUID owner, String name, int width, int height) {
        for (var item : loaded.entrySet()) {
            if (!item.getKey().owner().equals(owner) || !item.getKey().name().equals(name)) continue;
            var texture = item.getValue();
            return Math.round(texture.height() * Math.min(width / (float) texture.width(), height / (float) texture.height()));
        }
        return height;
    }

    private static void placeholder(GuiGraphicsExtractor g, int x, int y, int w, int h, int alpha) {
        g.fill(x, y, x + w, y + h, (alpha << 24) | 0xF6E9CF);
        if (w < 8 || h < 10) return;
        int margin = Math.max(2, Math.min(w, h) / 13);
        g.fill(x + margin, y + margin, x + w - margin, y + h - margin * 2, (alpha << 24) | 0xBEB4A2);
    }

    public boolean failed(UUID owner, String filename) {
        for (var key : missing) if (key.owner().equals(owner) && key.name().equals(filename)) return true;
        return false;
    }

    private void decode(Minecraft client, Key key, long token, com.playerdex.data.PhotoMetadata thumbnail) {
        if (generation != token) return;
        NativeImage image = null;
        try {
            var file = photos.path(key.owner(), key.name());
            var photo = thumbnail == null ? PhotoPng.read(file, key.edge()) : loadThumbnail(file, key, thumbnail);
            try {
                if (generation == token && textureBytes(photo.getWidth(), photo.getHeight()) <= BUDGET_BYTES) {
                    image = new NativeImage(photo.getWidth(), photo.getHeight(), false);
                    int[] row = new int[photo.getWidth()];
                    for (int y = 0; y < photo.getHeight(); y++) {
                        photo.getRGB(0, y, row.length, 1, row, 0, row.length);
                        for (int x = 0; x < row.length; x++) image.setPixel(x, y, row[x]);
                    }
                }
            } finally { photo.flush(); }
        } catch (IOException | RuntimeException badFile) {
            if (image != null) image.close();
            image = null;
        }
        var decoded = image;
        if (generation != token) {
            if (decoded != null) decoded.close();
            return;
        }
        client.execute(() -> {
            if (generation != token) {
                if (decoded != null) decoded.close();
                return;
            }
            pending.remove(key);
            if (decoded != null && upload(client, key, decoded)) return;
            missing.add(key);
            if (missing.size() > 64) missing.removeFirst();
        });
    }

    private static java.awt.image.BufferedImage loadThumbnail(java.nio.file.Path file, Key key,
                                                               com.playerdex.data.PhotoMetadata metadata) throws IOException {
        var source = PhotoPng.readFull(file);
        var area = com.playerdex.data.PhotoPaper.picture(source.getWidth(), source.getHeight(), metadata);
        if (area == null) return PhotoPng.downscale(source, key.edge());
        var crop = com.playerdex.data.PhotoPaper.cover(area, key.thumbnailAspect());
        return PhotoPng.downscale(source.getSubimage(crop.x(), crop.y(), crop.width(), crop.height()), key.edge());
    }

    private boolean upload(Minecraft client, Key key, NativeImage image) {
        int width = image.getWidth(), height = image.getHeight();
        long cost = textureBytes(width, height);
        while (!loaded.isEmpty() && (bytes + cost > BUDGET_BYTES || loaded.size() >= MAX_PREVIEWS)) {
            release(loaded.pollFirstEntry().getValue());
        }
        DynamicTexture texture = null;
        try {
            var id = Identifier.fromNamespaceAndPath("playerdex", "photo/" + namespace + "/" + key.owner() + "/" + key.name() + "/" + key.edge() + "/" + Integer.toUnsignedString(key.hashCode()));
            texture = new DynamicTexture(id::toString, image);
            client.getTextureManager().register(id, texture);
            loaded.put(key, new Texture(id, texture.getTextureView(), width, height, cost, System.nanoTime()));
            bytes += cost;
            return true;
        } catch (RuntimeException failure) {
            if (texture == null) image.close(); else texture.close();
            return false;
        }
    }

    public static long textureBytes(int width, int height) { return 8L * width * height; }

    @Override public void close() {
        generation++;
        loaded.values().forEach(this::release);
        loaded.clear();
        pending.clear();
        missing.clear();
        viewer = null;
    }

    private void release(Texture texture) {
        bytes -= texture.bytes();
        Minecraft.getInstance().getTextureManager().release(texture.id());
    }

    private record Key(UUID owner, String name, int edge, boolean viewer, double thumbnailAspect) {}
    private record Texture(Identifier id, com.mojang.blaze3d.textures.GpuTextureView view, int width, int height, long bytes, long loadedAt) {}
}
