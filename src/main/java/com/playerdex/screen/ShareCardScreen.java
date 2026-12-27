package com.playerdex.screen;

import com.mojang.blaze3d.platform.NativeImage;
import com.playerdex.data.PhotoExport;
import com.playerdex.data.PhotoPng;
import com.playerdex.data.ShareCard;
import com.playerdex.screen.BookLayout.Rect;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Util;
import net.minecraft.world.entity.player.PlayerModelType;
import net.minecraft.world.entity.player.PlayerSkin;
import org.lwjgl.system.Platform;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/** Shows a share card before it leaves the game, with or without the photo on it. */
final class ShareCardScreen extends Screen {
    private static final Logger LOGGER = LoggerFactory.getLogger("PlayerDex");
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("playerdex", "share_card");
    private static final Identifier LETTERS = Identifier.withDefaultNamespace("textures/font/ascii.png");
    private final Screen parent;
    private final ShareCard.Content content;
    private final PlayerSkin skin;
    private final Path photo;
    private boolean showPhoto;
    private boolean photoMissing;
    private BufferedImage card;
    private DynamicTexture texture;
    private boolean drawing, exporting;
    private int generation;
    private Component status = Component.empty();
    private Rect panel;

    ShareCardScreen(Screen parent, ShareCard.Content content, PlayerSkin skin, Path photo) {
        super(tr("title"));
        this.parent = parent;
        this.content = content;
        this.skin = skin;
        this.photo = photo;
        showPhoto = photo != null;
    }

    private static Component tr(String key, Object... args) { return Component.translatable("playerdex.card." + key, args); }

    static Rect panel(int width, int height) {
        int w = Math.min(width - 16, (height - 74) * ShareCard.WIDTH / ShareCard.HEIGHT);
        w = Math.clamp(w, 40, 720);
        int h = w * ShareCard.HEIGHT / ShareCard.WIDTH;
        return new Rect((width - w) / 2, Math.max(18, (height - h - 38) / 2), w, h);
    }

    @Override protected void init() {
        panel = panel(width, height);
        int rowWidth = Math.min(width - 16, Math.max(panel.width(), 260));
        var row = new Rect((width - rowWidth) / 2, panel.bottom() + 18, rowWidth, 16);
        int columns = photo == null ? 3 : 4;
        boolean ready = card != null && !exporting && !drawing;
        button(PhotoActions.Action.COPY.label(), row.column(0, columns, 4), () -> export(PhotoActions.Action.COPY)).active = ready;
        var save = button(PhotoActions.Action.SAVE.label(), row.column(1, columns, 4), () -> export(PhotoActions.Action.SAVE));
        save.active = ready;
        save.setTooltip(Tooltip.create(tr("save_tip")));
        if (photo != null) {
            var toggle = button(tr(showPhoto ? "photo_on" : "photo_off"), row.column(2, columns, 4), () -> {
                showPhoto = !showPhoto;
                card = null;
                rebuildWidgets();
            });
            toggle.active = !exporting && !drawing && !photoMissing;
        }
        button(Component.translatable("gui.back"), row.column(columns - 1, columns, 4), this::onClose);
        if (card == null && !drawing) drawCard();
    }

    private Button button(Component label, Rect area, Runnable action) {
        return addRenderableWidget(BookTheme.button(label, ignored -> action.run(), area.x(), area.y(), area.width(), area.height()));
    }

    private void drawCard() {
        drawing = true;
        int token = ++generation;
        // Textures and resources belong to the client thread. The drawing itself does not need it.
        int[] pixels = skinPixels(minecraft, skin);
        var letters = image(minecraft, LETTERS);
        boolean slim = skin.model() == PlayerModelType.SLIM;
        boolean withPhoto = showPhoto;
        Util.ioPool().execute(() -> {
            BufferedImage picture = null;
            boolean missing = false;
            if (withPhoto) try { picture = PhotoPng.read(photo, 1000); }
            catch (IOException | RuntimeException unreadable) { missing = true; }
            BufferedImage result = null;
            try { result = new ShareCard(letters).draw(content, pixels, slim, picture); }
            catch (RuntimeException failure) { LOGGER.warn("Could not draw a share card", failure); }
            var done = result;
            boolean noPhoto = missing;
            minecraft.execute(() -> {
                if (token != generation) return;
                drawing = false;
                photoMissing |= noPhoto;
                if (noPhoto) { showPhoto = false; status = Component.translatable("playerdex.photo.unavailable"); }
                if (done == null) status = tr("failed");
                else { card = done; upload(done); }
                if (minecraft.gui.screen() == this) {
                    // A failed drawing must not be retried on every rebuild.
                    if (done != null) rebuildWidgets();
                }
            });
        });
    }

    private void upload(BufferedImage image) {
        release();
        var pixels = new NativeImage(image.getWidth(), image.getHeight(), false);
        try {
            for (int y = 0; y < image.getHeight(); y++) for (int x = 0; x < image.getWidth(); x++) pixels.setPixel(x, y, image.getRGB(x, y));
            texture = new DynamicTexture(TEXTURE::toString, pixels);
            minecraft.getTextureManager().register(TEXTURE, texture);
        } catch (RuntimeException failure) {
            if (texture == null) pixels.close();
            LOGGER.warn("Could not show a share card", failure);
        }
    }

    private void release() {
        if (texture != null) Minecraft.getInstance().getTextureManager().release(TEXTURE);
        texture = null;
    }

    /** The skin that is on screen right now, whether it was downloaded, saved or is a default one. */
    static int[] skinPixels(Minecraft client, PlayerSkin skin) {
        var path = skin.body().texturePath();
        if (client.getTextureManager().getTexture(path) instanceof DynamicTexture dynamic) {
            var image = dynamic.getPixels();
            if (image != null && !image.isClosed() && image.getWidth() == 64 && image.getHeight() == 64) return image.getPixels();
        }
        var image = image(client, path);
        return image == null || image.getWidth() != 64 || image.getHeight() != 64 ? null : image.getRGB(0, 0, 64, 64, null, 0, 64);
    }

    private static BufferedImage image(Minecraft client, Identifier path) {
        var resource = client.getResourceManager().getResource(path);
        if (resource.isEmpty()) return null;
        try (var input = resource.get().open()) { return ImageIO.read(input); }
        catch (IOException | RuntimeException failure) { return null; }
    }

    private void export(PhotoActions.Action action) {
        if (card == null || exporting) return;
        exporting = true;
        status = action.pending();
        rebuildWidgets();
        var image = card;
        var game = minecraft.gameDirectory.toPath();
        long window = action == PhotoActions.Action.COPY && Platform.get() == Platform.WINDOWS
                ? com.playerdex.compat.GameCompat.win32Handle(minecraft.getWindow()) : 0;
        Util.ioPool().execute(() -> {
            Component result;
            Path file = null;
            try {
                file = Files.createTempFile("playerdex-card-", ".png");
                if (!ImageIO.write(image, "PNG", file.toFile())) throw new IOException("PNG writer is unavailable");
                if (action == PhotoActions.Action.COPY) PhotoExport.copy(file, window);
                else PhotoExport.save(file, game, "PlayerDex-card-" + content.name(), System.currentTimeMillis());
                result = Component.translatable(action == PhotoActions.Action.COPY ? "playerdex.photo.copied" : "playerdex.photo.saved");
            } catch (IOException | RuntimeException | LinkageError failure) {
                LOGGER.warn("Could not {} a share card", action, failure);
                result = Component.translatable(action == PhotoActions.Action.COPY ? "playerdex.photo.copy_failed" : "playerdex.photo.save_failed");
            } finally {
                if (file != null) try { Files.deleteIfExists(file); } catch (IOException ignored) { file.toFile().deleteOnExit(); }
            }
            var message = result;
            minecraft.execute(() -> {
                exporting = false;
                status = message;
                if (minecraft.gui.screen() == this) rebuildWidgets();
            });
        });
    }

    boolean ready() { return card != null && !drawing && !exporting; }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        g.fill(0, 0, width, height, 0xD0201513);
        TextFit.draw(g, font, title, new Rect(8, panel.y() - 14, width - 16, 12), true, 0xFFFFE8BF, x, y);
        g.fill(panel.x() - 2, panel.y() - 2, panel.right() + 2, panel.bottom() + 2, 0xFF3B2119);
        if (texture != null && card != null) com.playerdex.compat.GameCompat.blitSmooth(g, texture,
                panel.x(), panel.y(), panel.right(), panel.bottom());
        else {
            g.fill(panel.x(), panel.y(), panel.right(), panel.bottom(), 0xFFF6E9CF);
            TextFit.draw(g, font, status.getString().isEmpty() ? tr("drawing") : status, panel.inset(8), true, BookTheme.MUTED, x, y);
        }
        var line = new Rect(8, panel.bottom() + 5, width - 16, 10);
        TextFit.draw(g, font, status.getString().isEmpty() ? tr("private") : status, line, true, 0xFFF4EEE5, x, y);
        super.extractRenderState(g, x, y, delta);
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        return com.playerdex.PlayerDexClient.closeBook(this, event) || super.keyPressed(event);
    }
    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreenAndShow(parent); }
    @Override public void removed() {
        generation++;
        drawing = false;
        card = null;
        release();
    }
}
