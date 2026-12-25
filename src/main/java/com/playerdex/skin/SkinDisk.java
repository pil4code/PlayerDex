package com.playerdex.skin;

import com.playerdex.data.DexStore;
import com.playerdex.data.LocalFiles;
import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.ClientAsset;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.UUID;

public final class SkinDisk {
    private static final int SIZE = 64;
    private static final int MAX_BYTES = 64 * 1024;
    private final DexStore dex;
    private final Path root;
    // Owned by the client thread. Prevents duplicate pixel copies while a write is queued.
    private final HashMap<UUID, String> queued = new HashMap<>();

    // Checked once per session, so a skin file deleted by hand is saved again.
    private final java.util.HashSet<UUID> checked = new java.util.HashSet<>();

    public SkinDisk(DexStore dex) { this.dex = dex; root = dex.folder().resolve("skins"); }

    public Path path(UUID id) { return root.resolve(id + ".png"); }

    static String textureHash(String url) {
        if (url == null) return null;
        String hash = url.substring(url.lastIndexOf('/') + 1).toLowerCase(java.util.Locale.ROOT);
        return hash.matches("[0-9a-f]{32,64}") ? hash : null;
    }

    public void observe(Minecraft client, UUID id, PlayerSkin skin) {
        if (skin == null || !(skin.body() instanceof ClientAsset.DownloadedTexture body)) return;
        String hash = textureHash(body.url());
        var entry = dex.get(id);
        if (hash == null || entry == null || hash.equals(queued.get(id))) return;
        if (hash.equals(entry.identity().skinTexture()) && (!checked.add(id) || available(id))) return;
        var texture = client.getTextureManager().getTexture(body.texturePath());
        if (!(texture instanceof DynamicTexture dynamic)) return;
        NativeImage image = dynamic.getPixels();
        if (image == null || image.isClosed() || image.getWidth() != SIZE || image.getHeight() != SIZE) return;
        int[] pixels = image.getPixels();
        boolean slim = skin.model() == PlayerModelType.SLIM;
        long epoch = dex.skinDeletionRevision();
        long seenAt = entry.lastSeen();
        queued.put(id, hash);
        LocalFiles.submit(() -> {
            save(id, epoch, hash, seenAt, new Pixels(pixels, slim), false);
            return null;
        }).whenComplete((result, failure) -> client.execute(() -> queued.remove(id, hash)));
    }

    public boolean available(UUID id) { return Files.isRegularFile(path(id), LinkOption.NOFOLLOW_LINKS); }

    public long[] usage() throws IOException {
        long count = 0, bytes = 0;
        if (Files.isDirectory(root)) try (var list = Files.list(root)) {
            var iterator = list.iterator();
            while (iterator.hasNext()) {
                var path = iterator.next();
                if (path.getFileName().toString().matches("[0-9a-f-]{36}\\.png")
                        && Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS)) {
                    count++;
                    bytes += Files.size(path);
                }
            }
        }
        return new long[]{count, bytes};
    }

    public void clear(UUID owner) throws IOException {
        if (owner != null) Files.deleteIfExists(path(owner));
        else if (Files.isDirectory(root)) try (var files = Files.list(root)) {
            var list = files.filter(path -> path.getFileName().toString().matches("[0-9a-f-]{36}\\.png")).toList();
            for (var path : list) Files.deleteIfExists(path);
        }
    }

    public boolean save(UUID id, long epoch, String hash, long seen, Pixels pixels, boolean fetched) throws IOException {
        return save(id, epoch, hash, seen, pixels, fetched, () -> true);
    }

    boolean save(UUID id, long epoch, String hash, long seen, Pixels pixels, boolean fetched,
                 java.util.function.BooleanSupplier authorized) throws IOException {
        Files.createDirectories(root);
        Path temp = Files.createTempFile(root, "skin-", ".tmp");
        try {
            var png = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
            png.setRGB(0, 0, SIZE, SIZE, pixels.argb(), 0, SIZE);
            if (!ImageIO.write(png, "PNG", temp.toFile())) throw new IOException("PNG writer unavailable");
            synchronized (dex) {
                var entry = dex.get(id);
                if (!authorized.getAsBoolean() || entry == null || dex.skinDeletionRevision() != epoch || fetched && available(id)) return false;
                try { Files.move(temp, path(id), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING); }
                catch (java.nio.file.AtomicMoveNotSupportedException offline) { Files.move(temp, path(id), StandardCopyOption.REPLACE_EXISTING); }
                var facts = entry.identity().withSkin(hash, seen, pixels.slim());
                dex.put(entry.withIdentity(facts));
            }
            return true;
        } finally {
            Files.deleteIfExists(temp);
        }
    }

    public Pixels read(UUID id, boolean slim) throws IOException {
        Path path = path(id);
        if (!available(id) || Files.size(path) > MAX_BYTES) return null;
        return decode(Files.readAllBytes(path), slim);
    }

    static Pixels decode(byte[] bytes, boolean slim) throws IOException {
        try (var input = ImageIO.createImageInputStream(new ByteArrayInputStream(bytes))) {
            var readers = ImageIO.getImageReaders(input);
            if (!readers.hasNext()) throw new IOException("Skin is not a PNG");
            var reader = readers.next();
            try {
                reader.setInput(input, true, true);
                int height = reader.getHeight(0);
                if (!reader.getFormatName().equalsIgnoreCase("png") || reader.getWidth(0) != SIZE || height != SIZE && height != 32)
                    throw new IOException("Unexpected skin dimensions");
                var original = reader.read(0);
                if (height == SIZE) return new Pixels(original.getRGB(0, 0, SIZE, SIZE, null, 0, SIZE), slim);
                return new Pixels(legacy(original), false);
            } finally { reader.dispose(); }
        }
    }

    private static int[] legacy(BufferedImage skin) {
        // Mirror the two limbs from the 64×32 layout into the layers added in 1.8.
        var expanded = new BufferedImage(SIZE, SIZE, BufferedImage.TYPE_INT_ARGB);
        var g = expanded.createGraphics();
        try {
            g.drawImage(skin, 0, 0, null);
            mirror(g, skin, 4, 16, 20, 48, 4, 4);
            mirror(g, skin, 8, 16, 24, 48, 4, 4);
            mirror(g, skin, 8, 20, 16, 52, 4, 12);
            mirror(g, skin, 4, 20, 20, 52, 4, 12);
            mirror(g, skin, 0, 20, 24, 52, 4, 12);
            mirror(g, skin, 12, 20, 28, 52, 4, 12);
            mirror(g, skin, 44, 16, 36, 48, 4, 4);
            mirror(g, skin, 48, 16, 40, 48, 4, 4);
            mirror(g, skin, 48, 20, 32, 52, 4, 12);
            mirror(g, skin, 44, 20, 36, 52, 4, 12);
            mirror(g, skin, 40, 20, 40, 52, 4, 12);
            mirror(g, skin, 52, 20, 44, 52, 4, 12);
        } finally { g.dispose(); }
        return expanded.getRGB(0, 0, SIZE, SIZE, null, 0, SIZE);
    }

    private static void mirror(java.awt.Graphics2D g, BufferedImage skin, int sx, int sy, int dx, int dy, int w, int h) {
        g.drawImage(skin, dx, dy, dx + w, dy + h, sx + w, sy, sx, sy + h, null);
    }

    public record Pixels(int[] argb, boolean slim) {}
}
