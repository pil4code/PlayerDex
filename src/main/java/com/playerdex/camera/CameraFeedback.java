package com.playerdex.camera;

import com.mojang.blaze3d.platform.NativeImage;
import com.playerdex.data.CameraSettings;
import com.playerdex.data.PhotoStore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.server.packs.resources.Resource;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.awt.image.BufferedImage;
import java.awt.Rectangle;
import java.io.IOException;
import java.io.InputStream;

final class CameraFeedback {
    private static final Logger LOGGER = LoggerFactory.getLogger("PlayerDex");
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("playerdex", "camera_preview");
    private static final long FREEZE = 125_000_000;
    private static final long LIFETIME = 1_200_000_000;
    private static final long STATUS_LIFETIME = 3_000_000_000L;
    private ClientLevel level;
    private long savedAt;
    private long messageAt;
    private long messageLife = LIFETIME;
    private ClientLevel messageLevel;
    private Component message;
    private boolean hasTexture;
    private boolean freeze;
    private boolean develop;
    private boolean flash;
    private boolean sound;
    private boolean flashPlayed;
    private boolean ejectPlayed;
    private float printAspect;
    private float u0;
    private float u1;
    private float v0;
    private float v1;

    static InputStream openResource(Resource resource) {
        try {
            return resource.open();
        } catch (IOException exception) {
            LOGGER.warn("Could not open PlayerDex polaroid artwork", exception);
            return null;
        }
    }

    void status(Minecraft client, String key, long now) {
        message = Component.translatable(key);
        messageAt = now;
        messageLife = STATUS_LIFETIME;
        messageLevel = client.level;
    }

    void saved(Minecraft client, PhotoFrame.Composed photo, Component caption, CameraSettings options,
               boolean effects, long shutterAt, long now) {
        clear(client);
        this.level = client.level;
        savedAt = effects ? Math.max(now, shutterAt + ViewfinderOverlay.IRIS) : now;
        freeze = effects && options.freezeFrame();
        develop = effects && options.developPreview();
        flash = effects && options.flash();
        sound = effects && options.shutterSound();
        BufferedImage image = photo.image();
        printAspect = image.getWidth() / (float) image.getHeight();
        Rectangle scene = photo.scene();
        u0 = scene.x / (float) image.getWidth();
        u1 = (scene.x + scene.width) / (float) image.getWidth();
        v0 = scene.y / (float) image.getHeight();
        v1 = (scene.y + scene.height) / (float) image.getHeight();
        if (options.savedMessage()) {
            message = caption;
            messageAt = now;
            messageLife = 2_000_000_000L;
            messageLevel = client.level;
        }
        if (!freeze && !develop) {
            return;
        }
        float scale = Math.min(1, 480f / image.getHeight());
        int width = Math.max(1, Math.round(image.getWidth() * scale));
        int height = Math.max(1, Math.round(image.getHeight() * scale));
        if (scale < 1) {
            var reduced = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
            var graphics = reduced.createGraphics();
            graphics.setRenderingHint(java.awt.RenderingHints.KEY_INTERPOLATION,
                    java.awt.RenderingHints.VALUE_INTERPOLATION_BILINEAR);
            graphics.drawImage(image, 0, 0, width, height, null);
            graphics.dispose();
            image = reduced;
        }
        NativeImage pixels = new NativeImage(width, height, false);
        DynamicTexture texture = null;
        try {
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    pixels.setPixel(x, y, image.getRGB(x, y));
                }
            }
            texture = new DynamicTexture(TEXTURE::toString, pixels);
            client.getTextureManager().register(TEXTURE, texture);
            hasTexture = true;
        } catch (RuntimeException failure) {
            if (texture == null) {
                pixels.close();
            } else {
                texture.close();
            }
            LOGGER.warn("Could not show PlayerDex photo feedback", failure);
        }
    }

    boolean prepareTourPrint(Minecraft client, PhotoStore photos, CameraSettings settings) {
        var shot = photos.latest();
        if (shot == null) return false;
        try {
            var image = com.playerdex.data.PhotoPng.read(photos.path(shot.owner(), shot.filename()), 480);
            long now = System.nanoTime();
            var muted = settings.withCapture(false, false, true, settings.maxSubjects(), settings.maxZoom());
            saved(client, new PhotoFrame.Composed(image, new Rectangle(image.getWidth(), image.getHeight())),
                    Component.empty(), muted, true, now - ViewfinderOverlay.IRIS, now);
            image.flush();
            flash = false;
            message = null;
            return hasTexture;
        } catch (IOException | RuntimeException failure) {
            return false;
        }
    }

    void pinTourPrint(long now) {
        savedAt = now - FREEZE - 350_000_000;
    }

    void tick(Minecraft client, long now) {
        if (level != null && (level != client.level || now - savedAt >= LIFETIME)) {
            clear(client);
        }
        if (message != null && (messageLevel != client.level || now - messageAt >= messageLife)) {
            message = null;
            messageLevel = null;
        }
    }

    void clear(Minecraft client) {
        if (hasTexture) {
            client.getTextureManager().release(TEXTURE);
        }
        hasTexture = false;
        flashPlayed = ejectPlayed = false;
        level = null;
        message = null;
        messageLevel = null;
    }

    void draw(Minecraft client, GuiGraphicsExtractor graphics, ViewfinderFrame frame, CompactCameraLayout compact,
              boolean handheld, Component hint, long now) {
        if (level == client.level && level != null) {
            long elapsed = now - savedAt;
            if (sound && flash && !flashPlayed && elapsed >= 0) {
                flashPlayed = true;
                client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.SPYGLASS_STOP_USING, 2f, 0.12f));
            }
            if (sound && develop && !ejectPlayed && elapsed >= FREEZE) {
                ejectPlayed = true;
                client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.BOOK_PAGE_TURN, 1.45f, 0.24f));
            }
            int right = compact != null ? compact.body().right() : frame == null ? 0 : frame.right();
            int margin = graphics.guiWidth() - right;
            int previewWidth = Math.min(76, margin - 12);
            if (hasTexture && develop && elapsed >= FREEZE && elapsed < LIFETIME && previewWidth >= 20) {
                int heightLimit = Math.max(1, graphics.guiHeight() / 2);
                int width = previewWidth(previewWidth, heightLimit, printAspect);
                int height = Math.clamp(Math.round(width / printAspect), 1, heightLimit);
                double slide = Math.clamp((elapsed - FREEZE) / 220_000_000.0, 0.0, 1.0);
                var camera = frame != null && handheld ? new HandheldCameraLayout(frame) : null;
                int endX = graphics.guiWidth() - width - 10;
                // Compact's narrow body leaves a side margin for the developing
                // card. Use it for the entire animation to keep the strip clear.
                int startX = compact != null ? endX
                        : camera == null ? (graphics.guiWidth() - width) / 2 : camera.slotX() - width / 2;
                int startY = camera == null ? graphics.guiHeight() : camera.slotY();
                double ease = 1 - (1 - slide) * (1 - slide);
                int left = startX + (int) ((endX - startX) * ease);
                int top = startY + (int) ((graphics.guiHeight() - height - 10 - startY) * ease);
                graphics.blit(TEXTURE, left, top, left + width, top + height, 0, 1, 0, 1);
                double developProgress = Math.clamp((elapsed - FREEZE) / 850_000_000.0, 0.0, 1.0);
                int alpha = (int) (250 * (1 - developProgress));
                graphics.fill(left, top, left + width, top + height, (alpha << 24) | 0xFFF6DC);
            }
            if (flash && elapsed >= 0 && elapsed < 135_000_000) {
                int alpha = (int) (150 * (1 - elapsed / 135_000_000.0));
                graphics.fill(0, 0, graphics.guiWidth(), graphics.guiHeight(), (alpha << 24) | 0xFFFFFF);
            }
        }
        var shown = message != null && messageLevel == client.level ? message : hint;
        if (shown != null) {
            var camera = frame != null && handheld ? new HandheldCameraLayout(frame) : null;
            int y = compact != null ? compact.shutter().y() - client.font.lineHeight - 3
                    : camera != null ? Math.min(graphics.guiHeight() - 11, camera.y(555) + 4)
                    : frame == null ? Math.max(8, graphics.guiHeight() - 38) : frame.top() - 12;
            if (y >= 0) {
                String label = client.font.plainSubstrByWidth(shown.getString(), Math.max(0, graphics.guiWidth() - 4));
                int half = client.font.width(label) / 2 + 4;
                // The developing print slides underneath, and a bright world can wash out plain text.
                graphics.nextStratum();
                graphics.fill(graphics.guiWidth() / 2 - half, y - 2, graphics.guiWidth() / 2 + half, y + 10, 0xB8151B1F);
                graphics.centeredText(client.font, label, graphics.guiWidth() / 2, y, 0xFFF4EEE5);
            }
        }
    }

    static int previewWidth(int availableWidth, int availableHeight, float aspect) {
        return Math.max(1, Math.min(availableWidth, (int) (availableHeight * aspect)));
    }

    void drawFreeze(GuiGraphicsExtractor graphics, ViewfinderFrame frame, long now) {
        long elapsed = now - savedAt;
        if (hasTexture && freeze && elapsed >= 0 && elapsed < FREEZE) {
            graphics.blit(TEXTURE, frame.left(), frame.top(), frame.right(), frame.bottom(),
                    u0, u1, v0, v1);
        }
    }
}
