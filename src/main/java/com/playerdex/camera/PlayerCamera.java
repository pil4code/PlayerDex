package com.playerdex.camera;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.platform.NativeImage;
import com.playerdex.DexControls;
import com.playerdex.PlayerDexClient;
import com.playerdex.data.DexStore;
import com.playerdex.data.PhotoStore;
import com.playerdex.data.PhotoAspect;
import com.playerdex.data.PhotoQuality;
import com.playerdex.data.CameraPreferences.Option;
import com.playerdex.data.CameraSettings;
import com.playerdex.collection.Rarity;
import com.playerdex.mixin.CameraMouseAccess;
import com.playerdex.screen.PhotoTextures;
import com.playerdex.screen.PhotoActions;
import com.playerdex.screen.PlayerDexArt;
import com.playerdex.tracking.PlayerFilter;
import com.playerdex.tracking.ResolvedSkinView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector4f;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

public final class PlayerCamera {
    private static final Logger LOGGER = LoggerFactory.getLogger("PlayerDex");
    private static final long COOLDOWN = Duration.ofMillis(750).toNanos();
    private static final long SECOND = Duration.ofSeconds(1).toNanos();
    private static final long FOCUS = Duration.ofMillis(75).toNanos();
    private static final long REQUEST_TIMEOUT = Duration.ofMillis(350).toNanos();
    private static final long READBACK_TIMEOUT = Duration.ofSeconds(5).toNanos();
    private static final double[] SIGHT_POINTS = {0.55, 0.85, 0.23};

    private final DexStore dex;
    private final PhotoStore photos;
    private final DexControls controls;
    private final CameraControlsOverlay controlOverlay = new CameraControlsOverlay();
    private final CameraControlLayout.Cache controlGeometry = new CameraControlLayout.Cache();
    private final PhotoTextures playbackTextures;
    private final CameraZoom zoom = new CameraZoom();
    private final CameraFeedback feedback = new CameraFeedback();
    private final ViewfinderOverlay overlay = new ViewfinderOverlay();
    private double baseFov;
    private double aspectStart;
    private double aspectTarget;
    private long aspectAt;
    private boolean selfie;
    private boolean freeCursor;
    private boolean grabWhenFocused;
    private boolean blockCursorUntilRelease;
    private boolean confirmDelete;
    private PhotoStore.SavedPhoto playback;
    private boolean exportingPlayback;
    private String playbackMessage = "";
    private ClientLevel modeLevel;
    private CameraSettings tourSettings;
    private boolean tourHover;
    private boolean tourShutter;
    private boolean tourDevelop;

    private CameraSettings settings() { return tourSettings == null ? dex.cameraSettings() : tourSettings; }

    public boolean showForTour(Minecraft client, String style, String aspect, boolean hover,
                               boolean grid, boolean selfPortrait, boolean shutter, boolean review, boolean develop) {
        var current = dex.cameraSettings();
        var preferences = current.preferences().with(Option.STYLE, style).with(Option.ASPECT, aspect);
        if (grid) preferences = preferences.with(Option.GRID, "on");
        tourSettings = current.withPreferences(preferences, current.playerDexZoom(), current.scaleSensitivity());
        tourHover = hover;
        if (!canUseCamera(client)) return false;
        entered = System.nanoTime();
        zoom.reset(entered);
        aspectStart = aspectTarget = tourSettings.apertureAspect();
        aspectAt = entered;
        modeLevel = client.level;
        selfie = selfPortrait;
        tourShutter = shutter;
        if (review) playback = photos.latest();
        tourDevelop = develop && feedback.prepareTourPrint(client, photos, tourSettings);
        return (!review || playback != null) && (!develop || tourDevelop);
    }

    public boolean tourFrameReady() { return lastFrame != null; }
    private long entered;
    private long lowered;
    private long pickupAt;
    private long shutterAt;
    private long nextRequest = System.nanoTime();
    private Request request;
    private long timerStarted;
    private long timerEnds;
    private long lastBeep;
    private Preview preview;
    private Preview lastFrame;
    private ClientLevel lastFrameLevel;
    private Exposure pending;
    private final com.playerdex.KeyPresses keyPresses = new com.playerdex.KeyPresses();
    private long deleteArmedAt;
    private String emptyReason = "playerdex.camera.no_target";

    public PlayerCamera(DexStore dex, PhotoStore photos, DexControls controls) {
        this.dex = dex;
        this.photos = photos;
        this.controls = controls;
        playbackTextures = new PhotoTextures(photos);
    }

    public void toggleViewfinder(Minecraft client) {
        if (modeLevel != null) {
            exit();
        } else if (canUseCamera(client)) {
            entered = System.nanoTime();
            zoom.reset(entered);
            aspectStart = aspectTarget = settings().apertureAspect();
            aspectAt = entered;
            modeLevel = client.level;
            if (!trackingAllowed(client)) feedback.status(client, com.playerdex.tracking.EncounterTracker.pauseReason(client, dex), entered);
        } else if (client.player != null && client.gui.screen() == null) {
            String reason = renderFault ? "playerdex.camera.hooks_failed"
                    : !settings().preferences().enabled(Option.HOOKS) ? "playerdex.camera.turned_off"
                    : client.player.isSpectator() ? "playerdex.camera.spectating" : null;
            if (reason != null) client.gui.hud.setOverlayMessage(Component.translatable(reason), false);
        }
    }

    public boolean openFromBook(Minecraft client, boolean raised) {
        if (client.player == null || client.level == null || client.player.isSpectator()
                || client.getCameraEntity() != client.player) {
            return false;
        }
        client.gui.setScreen(null);
        toggleViewfinder(client);
        if (raised && active(client)) {
            if (settings().hasCameraBody()) entered -= ViewfinderOverlay.TRANSITION;
            else pickupAt = entered;
        }
        return active(client);
    }

    private final ArrayList<TargetSelection.Candidate<PhotoStore.Subject>> candidates = new ArrayList<>();
    private boolean renderFault;
    public void disableAfterRenderFailure(RuntimeException failure) {
        if (renderFault) return;
        renderFault = true;
        LOGGER.warn("Disabled PlayerDex camera rendering for this session", failure);
        var client = Minecraft.getInstance();
        close(client);
        client.gui.hud.setOverlayMessage(Component.translatable("playerdex.camera.hooks_failed"), false);
    }

    public boolean exit() {
        boolean wasOpen = modeLevel != null;
        if (wasOpen) {
            lowered = System.nanoTime();
            var client = Minecraft.getInstance();
            restoreCursor(client);
            feedback.clear(client);
            controlOverlay.clear();
            closePlayback();
        }
        // A shot that was already taken still gets saved. Only close() discards it.
        candidates.clear();
        modeLevel = null;
        selfie = false;
        request = null;
        timerEnds = 0;
        preview = null;
        pickupAt = 0;
        return wasOpen;
    }

    public boolean active(Minecraft client) {
        return modeLevel != null && modeLevel == client.level && canUseCamera(client);
    }

    public boolean escape() {
        if (confirmDelete) {
            confirmDelete = false;
            return true;
        }
        if (playback != null) {
            closePlayback();
            return true;
        }
        if (timerEnds != 0) {
            timerEnds = 0;
            return true;
        }
        return exit();
    }

    public boolean openMenuKey(Minecraft client, net.minecraft.client.input.KeyEvent event) {
        if (!controls.actions().get(CameraAction.MENU).matches(event)) {
            return false;
        }
        perform(client, CameraAction.MENU);
        return true;
    }

    public void inputs(Minecraft client) {
        updateCursor(client);
        for (CameraAction action : CameraAction.values()) {
            var binding = controls.actions().get(action);
            boolean repeats = action == CameraAction.ZOOM_IN || action == CameraAction.ZOOM_OUT || action == CameraAction.SHUTTER;
            if (!repeats && binding != null) {
                if (keyPresses.fresh(binding) && !controls.viewfinder().same(binding)) perform(client, action);
                continue;
            }
            while (binding != null && binding.consumeClick()) {
                if (!controls.viewfinder().same(binding)) {
                    perform(client, action);
                }
            }
        }
    }

    public boolean mouseButton(Minecraft client, MouseButtonInfo button, int action) {
        if (tourSettings != null) return true;
        if (!active(client) || client.gui.screen() != null) {
            return false;
        }
        var key = InputConstants.Type.MOUSE.getOrCreate(button.button());
        if (controls.viewfinder().matches(key) && !freeCursor) {
            return false;
        }
        if (controls.cursor().matches(key)) {
            controls.cursor().setDown(action == InputConstants.PRESS);
            updateCursor(client);
            return true;
        }
        updateCursor(client);
        if (action == InputConstants.PRESS && freeCursor && button.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            var window = client.getWindow();
            var hit = controlOverlay.hit(client.mouseHandler.getScaledXPos(window), client.mouseHandler.getScaledYPos(window));
            if (hit != null) {
                perform(client, hit);
            }
            return true;
        }
        for (CameraAction bound : CameraAction.values()) {
            var binding = controls.actions().get(bound);
            if (binding != null && binding.matches(key)) {
                if (action == InputConstants.PRESS) {
                    perform(client, bound);
                }
                return true;
            }
        }
        if (action == InputConstants.PRESS && button.button() == InputConstants.MOUSE_BUTTON_LEFT) {
            if (!freeCursor) {
                perform(client, CameraAction.SHUTTER);
            }
            return true;
        }
        return freeCursor;
    }

    public boolean isCursorFree(Minecraft client) {
        return freeCursor && active(client);
    }

    private void updateCursor(Minecraft client) {
        if (client.gui.screen() != null) {
            return;
        }
        boolean held = controls.cursor().isDown() && !controls.cursor().same(controls.viewfinder());
        if (!held) {
            blockCursorUntilRelease = false;
        }
        if (!client.isWindowActive() || !active(client) || !held || blockCursorUntilRelease) {
            if (!client.isWindowActive() && freeCursor) {
                blockCursorUntilRelease = true;
            }
            restoreCursor(client);
        } else if (!freeCursor) {
            freeCursor = true;
            // A mouse button released while using the HUD never reaches
            // vanilla. Clear any held desktop mouse action before taking it.
            clearClick(client.options.keyAttack);
            clearClick(client.options.keyUse);
            clearClick(client.options.keyPickItem);
            client.mouseHandler.releaseMouse();
            clearMouseDelta(client);
        }
    }

    private static void clearClick(net.minecraft.client.KeyMapping key) {
        key.setDown(false);
        while (key.consumeClick()) {
            // Discard input already queued before the cursor was released.
        }
    }

    private void restoreCursor(Minecraft client) {
        if (freeCursor) {
            freeCursor = false;
            grabWhenFocused = true;
        }
        if (grabWhenFocused && client.isWindowActive()) {
            grabWhenFocused = false;
            if (client.player != null && client.level != null && client.gui.screen() == null) {
                client.mouseHandler.grabMouse();
                clearMouseDelta(client);
            }
        }
    }

    private static void clearMouseDelta(Minecraft client) {
        if (client.mouseHandler instanceof CameraMouseAccess mouse) {
            mouse.playerdex$setDeltaX(0);
            mouse.playerdex$setDeltaY(0);
            mouse.playerdex$ignoreFirstMove(true);
        }
    }

    void perform(Minecraft client, CameraAction action) {
        if (!active(client)) {
            return;
        }
        if (action.option() != null) {
            dex.cycleCameraOption(action.option());
            return;
        }
        switch (action) {
            case SELFIE -> toggleSelfie(client);
            case ZOOM_IN -> adjustZoom(client, 1);
            case ZOOM_OUT -> adjustZoom(client, -1);
            case SHUTTER -> request(client);
            case MENU -> {
                closePlayback();
                request = null;
                timerEnds = 0;
                freeCursor = false;
                grabWhenFocused = false;
                client.setScreenAndShow(new CameraMenuScreen(this, dex, controls));
            }
            case PLAYBACK -> {
                if (playback != null) {
                    closePlayback();
                } else {
                    timerEnds = 0;
                    playback = photos.latest();
                    if (playback == null) {
                        feedback.status(client, "playerdex.camera.no_photos", System.nanoTime());
                    }
                }
            }
            case DELETE -> deletePlayback(client);
            case COPY_IMAGE -> outputPlayback(client, PhotoActions.Action.COPY);
            case SAVE_PNG -> outputPlayback(client, PhotoActions.Action.SAVE);
            case SHOW_IN_BOOK -> {
                if (playback != null) {
                    var photo = playback;
                    exit();
                    PlayerDexClient.showPhoto(client, photo);
                }
            }
            default -> { }
        }
    }

    private void outputPlayback(Minecraft client, PhotoActions.Action action) {
        var photo = playback;
        if (photo == null || exportingPlayback) {
            return;
        }
        confirmDelete = false;
        exportingPlayback = true;
        playbackMessage = action.pending().getString();
        PhotoActions.run(client, photos, photo.owner(), photo.filename(), action, result -> {
            if (playback == photo) {
                exportingPlayback = false;
                playbackMessage = result.getString();
            }
        });
    }

    void menuClosed(Minecraft client) {
        blockCursorUntilRelease = controls.cursor().isDown();
        clearMouseDelta(client);
    }

    private void deletePlayback(Minecraft client) {
        if (playback == null) {
            return;
        }
        if (!confirmDelete) {
            confirmDelete = true;
            deleteArmedAt = System.nanoTime();
            return;
        }
        // The second half of a double-click is not an answer to "Confirm?".
        if (System.nanoTime() - deleteArmedAt < 600_000_000L) return;
        var photo = playback;
        closePlayback();
        com.playerdex.data.LocalFiles.submit(() -> { synchronized (dex) { return photos.deleteCapture(photo); } })
                .whenComplete((ok, failure) -> client.execute(() -> {
                    if (failure != null || !Boolean.TRUE.equals(ok)) feedback.status(client, "playerdex.camera.error", System.nanoTime());
                }));
    }

    private void closePlayback() {
        playback = null;
        confirmDelete = false;
        exportingPlayback = false;
        playbackMessage = "";
        playbackTextures.close();
    }

    public boolean isSelfie(Minecraft client) {
        return selfie && active(client);
    }

    public void toggleSelfie(Minecraft client) {
        if (active(client)) {
            selfie = !selfie;
        }
    }

    public boolean hidesLabel(Minecraft client, boolean player) {
        if (!active(client)) {
            return false;
        }
        String mode = settings().preferences().get(Option.NAMETAGS);
        return mode.equals("all") || (player && mode.equals("players"));
    }

    private boolean trackingAllowed(Minecraft client) {
        return com.playerdex.tracking.EncounterTracker.allowed(client, dex);
    }

    private boolean canUseCamera(Minecraft client) {
        return !renderFault && settings().preferences().enabled(Option.HOOKS) && client.isWindowActive() && client.level != null && client.player != null
                && (client.gui.screen() == null || client.gui.screen() instanceof CameraMenuScreen)
                && !client.player.isSpectator() && client.getCameraEntity() == client.player
                && !client.isPaused();
    }

    public boolean adjustZoom(Minecraft client, int direction) {
        if (tourSettings != null || !active(client) || client.gui.screen() != null || direction == 0 || !settings().zoomEnabled()) {
            return false;
        }
        zoom.adjust(direction, System.nanoTime(), settings().maxZoom());
        return true;
    }

    public void observeBaseFov(double fov) {
        baseFov = fov;
    }

    public float renderFov(Minecraft client, float normalFov) {
        if (!active(client) || !settings().zoomEnabled()) {
            return normalFov;
        }
        double magnification = zoom.sample(System.nanoTime());
        return magnification > 1 ? (float) CameraZoom.fovAtZoom(normalFov, magnification) : normalFov;
    }

    public double mouseScale(Minecraft client) {
        if (isCursorFree(client)) {
            return 0;
        }
        var settings = settings();
        return active(client) && settings.scaleSensitivity() && settings.zoomEnabled()
                ? 1 / zoom.sample(System.nanoTime()) : 1;
    }

    public void request(Minecraft client) {
        if (!trackingAllowed(client)) {
            feedback.status(client, com.playerdex.tracking.EncounterTracker.pauseReason(client, dex), System.nanoTime());
            return;
        }
        long now = System.nanoTime();
        if (timerEnds != 0) {
            // The second half of a double-click should not stop the timer it just started.
            if (now - timerStarted >= 400_000_000L) timerEnds = 0;
            return;
        }
        int seconds = settings().preferences().timer();
        if (seconds > 0) {
            if (readyToShoot(client, now)) {
                timerStarted = now;
                timerEnds = now + seconds * SECOND;
                lastBeep = seconds + 1;
            }
            return;
        }
        shoot(client, now);
    }

    private boolean readyToShoot(Minecraft client, long now) {
        return active(client) && client.gui.screen() == null && playback == null && now - nextRequest >= 0 && pending == null && request == null;
    }

    private void tickTimer(Minecraft client, long now) {
        if (timerEnds == 0) return;
        if (!active(client) || client.gui.screen() != null || !trackingAllowed(client)) {
            timerEnds = 0;
            return;
        }
        if (now >= timerEnds) {
            timerEnds = 0;
            shoot(client, now);
            return;
        }
        long left = secondsLeft(now);
        if (left < lastBeep) {
            lastBeep = left;
            if (dex.collectionSettings().uiEffects() && settings().shutterSound()) client.getSoundManager().play(
                    SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), left <= 3 ? 1.9f : 1.3f, 0.16f));
        }
    }

    private long secondsLeft(long now) { return Math.max(1, Math.ceilDiv(timerEnds - now, SECOND)); }

    private void shoot(Minecraft client, long now) {
        if (readyToShoot(client, now)) {
            entered = now - ViewfinderOverlay.TRANSITION;
            request = new Request(modeLevel, now);
            if (dex.collectionSettings().uiEffects() && settings().shutterSound() && preview != null && !preview.subjects.isEmpty()) {
                client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK.value(), 1.65f, 0.12f));
            }
            nextRequest = now + COOLDOWN;
        }
    }

    public void tick(Minecraft client) {
        long now = System.nanoTime();
        if (!active(client)) {
            exit();
        }
        tickTimer(client, now);
        if (lastFrameLevel != client.level || (modeLevel == null && now - lowered >= ViewfinderOverlay.TRANSITION)) {
            lastFrame = null;
            lastFrameLevel = null;
        }
        if (request != null && now - request.started >= REQUEST_TIMEOUT) {
            request = null;
            feedback.status(client, "playerdex.camera.no_target", now);
        }
        if (pending != null && (pending.level != client.level || now - pending.request.started >= READBACK_TIMEOUT)) {
            if (pending.level == client.level) {
                fail(client, pending, new IOException("Photo framebuffer readback timed out"));
            } else {
                pending = null;
            }
        }
        feedback.tick(client, now);
    }

    public void close(Minecraft client) {
        exit();
        pending = null;
        feedback.clear(client);
    }

    public void prepare(Minecraft client, GameRenderer renderer, Matrix4f projection) {
        preview = null;
        if (!active(client)) {
            return;
        }
        var state = renderer.gameRenderState();
        var target = renderer.mainRenderTarget();
        var settings = settings();
        var aspect = settings.preferences().aspect();
        int guiScale = state.windowRenderState.guiScale;
        double ratio = frameAspect(aspect.ratio(), System.nanoTime());
        var preferences = settings.preferences();
        boolean pocket = settings.viewfinderStyle().equals("compact");
        int shift = client.gui.screen() instanceof CameraMenuScreen menu ? menu.previewStart(target.width / guiScale) : 0;
        int previewWidth = target.width - shift * guiScale;
        var compact = pocket ? CompactCameraLayout.fit(previewWidth, target.height, guiScale, ratio,
                preferences.uiScale(), preferences.compactSize()) : null;
        if (compact != null && shift > 0) compact = compact.shifted(shift);
        var frame = pocket ? compact == null ? null : compact.frame()
                : ViewfinderFrame.fit(previewWidth, target.height, guiScale, ratio, settings.hasCameraBody(), preferences.uiScale());
        if (!pocket && frame != null && shift > 0) frame = frame.shifted(shift);
        var camera = state.levelRenderState.cameraRenderState;
        float verticalScale = camera.projectionMatrix.m11();
        if (frame == null || !camera.initialized || camera.isPanoramicMode || client.getConnection() == null
                || !Float.isFinite(verticalScale) || verticalScale <= 0) {
            return;
        }

        double renderedFov = Math.toDegrees(2 * Math.atan(1.0 / verticalScale));
        double baseline = baseFov > 0 ? baseFov : client.options.fov().get();
        double magnification = CameraZoom.effectiveZoom(baseline, renderedFov);
        var transform = new Matrix4f(projection).mul(camera.viewRotationMatrix);
        double limit = settings().maxPhotoDistance();
        boolean nametagsHidden = hidesLabel(client, true);
        boolean tooFar = false;
        candidates.clear();
        if (trackingAllowed(client)) for (var rendered : state.levelRenderState.entityRenderStates) {
            if (!(rendered instanceof AvatarRenderState avatar) || avatar.isInvisible || avatar.isSpectator) {
                continue;
            }
            boolean local = avatar.id == client.player.getId();
            // Minecraft can submit the controlled avatar separately from the
            // client's entity lookup. Still require its actual rendered state.
            var entity = local ? client.player : modeLevel.getEntity(avatar.id);
            if (!(entity instanceof AbstractClientPlayer player) || player.isRemoved() || !player.isAlive()
                    || player.isInvisibleTo(client.player)) {
                continue;
            }
            if (local ? !isSelfie(client) : !PlayerFilter.isLikelyRealPlayer(player.getUUID(), client.player.getUUID())) {
                continue;
            }
            var info = client.getConnection().getPlayerInfo(player.getUUID());
            String name = local ? com.playerdex.UiText.get("screen.playerdex.me") : info == null ? null : info.getProfile().name();
            if (name == null || name.isBlank()) {
                continue;
            }
            var feet = new Vec3(avatar.x, avatar.y, avatar.z);
            if (avatar.passengerOffset != null) {
                feet = feet.add(avatar.passengerOffset);
            }
            double distance = Math.max(camera.pos.distanceToSqr(feet), client.player.position().distanceToSqr(feet));
            if (distance > limit * limit) {
                // Only trace distant players for a shot, to explain why it found nobody.
                tooFar |= request != null && !tooFar && visiblePoint(client, transform, camera.pos, feet, avatar.boundingBoxHeight,
                        target.width, target.height, frame) != null;
                continue;
            }
            var point = visiblePoint(client, transform, camera.pos, feet, avatar.boundingBoxHeight,
                    target.width, target.height, frame);
            if (point != null) {
                var subject = new PhotoStore.Subject(local ? DexStore.ME : player.getUUID(), name);
                var headPoint = project(transform, camera.pos, feet.add(0, avatar.boundingBoxHeight, 0),
                        target.width, target.height, frame.guiScale());
                var feetPoint = project(transform, camera.pos, feet, target.width, target.height, frame.guiScale());
                double visibleHeight = headPoint != null && feetPoint != null
                        ? TargetSelection.visibleHeight(frame, headPoint.y, feetPoint.y) : frame.height();
                var body = projectedBody(transform, camera.pos, feet, avatar.boundingBoxWidth, avatar.boundingBoxHeight,
                        target.width, target.height, frame.guiScale());
                // Vanilla uses the styled nameTag component, which may include
                // rank and team text. Keep that world label and skip our duplicate.
                var namePoint = nametagsHidden || avatar.nameTag == null || avatar.nameTagAttachment == null ? null
                        : project(transform, camera.pos, feet.add(avatar.nameTagAttachment),
                                target.width, target.height, frame.guiScale());
                boolean worldNametag = namePoint != null && frame.contains(namePoint.x, namePoint.y);
                candidates.add(new TargetSelection.Candidate<>(subject, subject.uuid(), true, distance, point.x, point.y,
                        visibleHeight, body, worldNametag));
            }
        }
        var ordered = TargetSelection.ordered(candidates, frame, limit, settings.preferences().minimumSubjectPercent());
        emptyReason = tooFar ? "playerdex.camera.too_far" : candidates.isEmpty() ? "playerdex.camera.no_target" : "playerdex.camera.too_small";
        preview = new Preview(frame, compact, settings, target.width, target.height, magnification, ordered.size(),
                TargetSelection.markers(ordered, settings.maxSubjects()), aspect, settings.preferences().quality());
    }

    private static Point project(Matrix4f projection, Vec3 origin, Vec3 point, int width, int height, int guiScale) {
        Vec3 offset = point.subtract(origin);
        var clip = new Vector4f((float) offset.x, (float) offset.y, (float) offset.z, 1).mul(projection);
        if (clip.w <= 0.05f) return null;
        return new Point((1 + clip.x / clip.w) * width / (2.0 * guiScale),
                (1 - clip.y / clip.w) * height / (2.0 * guiScale));
    }

    private static CameraBounds projectedBody(Matrix4f projection, Vec3 origin, Vec3 feet, float bodyWidth,
                                              float bodyHeight, int width, int height, int scale) {
        double left = Double.POSITIVE_INFINITY;
        double top = Double.POSITIVE_INFINITY;
        double right = Double.NEGATIVE_INFINITY;
        double bottom = Double.NEGATIVE_INFINITY;
        for (int corner = 0; corner < 8; corner++) {
            double x = (corner & 1) == 0 ? -bodyWidth / 2 : bodyWidth / 2;
            double y = (corner & 2) == 0 ? 0 : bodyHeight;
            double z = (corner & 4) == 0 ? -bodyWidth / 2 : bodyWidth / 2;
            var point = project(projection, origin, feet.add(x, y, z), width, height, scale);
            if (point == null) return null;
            left = Math.min(left, point.x);
            top = Math.min(top, point.y);
            right = Math.max(right, point.x);
            bottom = Math.max(bottom, point.y);
        }
        int l = (int) Math.floor(left);
        int t = (int) Math.floor(top);
        return new CameraBounds(l, t, (int) Math.ceil(right) - l, (int) Math.ceil(bottom) - t);
    }

    private double frameAspect(double target, long now) {
        double progress = Math.clamp((now - aspectAt) / 200_000_000.0, 0, 1);
        double current = aspectStart + (aspectTarget - aspectStart) * (progress * progress * (3 - 2 * progress));
        if (request != null || !dex.collectionSettings().uiEffects()) {
            aspectStart = aspectTarget = target;
            return target;
        }
        if (target != aspectTarget) {
            aspectStart = current;
            aspectTarget = target;
            aspectAt = now;
        }
        return current;
    }

    private static Point visiblePoint(Minecraft client, Matrix4f projection, Vec3 origin, Vec3 feet,
                                      float height, int width, int framebufferHeight, ViewfinderFrame frame) {
        for (double fraction : SIGHT_POINTS) {
            Vec3 point = feet.add(0, fraction * height, 0);
            var projected = project(projection, origin, point, width, framebufferHeight, frame.guiScale());
            if (projected != null && frame.contains(projected.x, projected.y)
                    && client.level.clip(new ClipContext(origin, point, ClipContext.Block.VISUAL,
                    ClipContext.Fluid.NONE, client.player)).getType() == HitResult.Type.MISS) {
                return projected;
            }
        }
        return null;
    }

    public void beforeGui(Minecraft client, GameRenderer renderer, boolean renderedWorld) {
        Preview frame = renderedWorld && active(client) ? preview : null;
        preview = null;
        var target = renderer.mainRenderTarget();
        if (frame != null && frame.matches(target.width, target.height, renderer.gameRenderState().windowRenderState.guiScale)) {
            lastFrame = frame;
            lastFrameLevel = client.level;
            if (client.gui.screen() == null && request != null && request.level == modeLevel
                    && (!dex.collectionSettings().uiEffects() || System.nanoTime() - request.started >= FOCUS)) {
                photograph(client, renderer, frame);
            }
        } else {
            frame = null;
        }
        if ((client.gui.screen() != null && !(client.gui.screen() instanceof CameraMenuScreen)) || client.level == null) {
            return;
        }
        var graphics = new GuiGraphicsExtractor(client, renderer.gameRenderState().guiRenderState, 0, 0);
        long now = System.nanoTime();
        // Pin a render-only animation frame for the maintainer review without firing the shutter.
        if (tourShutter) shutterAt = now - ViewfinderOverlay.IRIS / 4;
        if (tourDevelop) feedback.pinTourPrint(now);
        boolean effects = tourSettings == null && dex.collectionSettings().uiEffects();
        if (frame != null) {
            long duration = frame.compact != null ? 200_000_000 : ViewfinderOverlay.TRANSITION;
            double transition = effects ? Math.clamp((now - entered) / (double) duration, 0, 1) : 1;
            var layout = controlLayout(graphics, frame, freeCursor || tourHover);
            feedback.drawFreeze(graphics, frame.frame, now);
            overlay.draw(graphics, client.font, frame.frame, frame.compact, layout, frame.settings, frame.subjects, frame.zoom,
                    dex.lifetimePhotos(), transition, true, effects || tourShutter, effects || tourShutter ? now - shutterAt : -1, now);
            graphics.nextStratum();
            int slide = ViewfinderOverlay.slide(frame.compact, graphics.guiHeight(), transition);
            boolean interactive = client.gui.screen() == null;
            drawPickupFade(graphics, frame.settings, now);
            controlOverlay.draw(client, graphics, layout, controls, frame.settings,
                    interactive && freeCursor && slide == 0, selfie, playback, confirmDelete, playbackMessage, playbackTextures, slide, effects && now - shutterAt >= 0 && now - shutterAt < ViewfinderOverlay.IRIS, tourHover);
        } else if (effects && lastFrame != null && lastFrameLevel == client.level
                && now - lowered < ViewfinderOverlay.TRANSITION
                && lastFrame.matches(target.width, target.height, renderer.gameRenderState().windowRenderState.guiScale)) {
            double transition = 1 - (now - lowered) / (double) ViewfinderOverlay.TRANSITION;
            overlay.draw(graphics, client.font, lastFrame.frame, lastFrame.compact, controlLayout(graphics, lastFrame, false),
                    lastFrame.settings, List.of(), lastFrame.zoom,
                    dex.lifetimePhotos(), transition, false, true, -1, now);
        }
        if (playback == null && active(client) && client.gui.screen() == null) {
            feedback.draw(client, graphics, frame == null ? null : frame.frame, frame == null ? null : frame.compact,
                    settings().hasCameraBody(), frame == null ? null : hint(client), now);
            if (frame != null) drawCaptureNotes(client, graphics, frame, now);
        }
        if (frame != null && client.gui.screen() == null) {
            controlOverlay.drawTooltip(graphics, client.font);
        } else {
            controlOverlay.clear();
        }
        if (client.gui.screen() instanceof CameraMenuScreen menu && active(client)) {
            graphics.nextStratum();
            menu.extractRenderState(graphics, (int) client.mouseHandler.getScaledXPos(client.getWindow()),
                    (int) client.mouseHandler.getScaledYPos(client.getWindow()), 0);
            graphics.extractDeferredElements((int) client.mouseHandler.getScaledXPos(client.getWindow()),
                    (int) client.mouseHandler.getScaledYPos(client.getWindow()), 0);
        }
    }

    private void drawPickupFade(GuiGraphicsExtractor g, CameraSettings settings, long now) {
        if (pickupAt == 0) return;
        double remain = 1 - (now - pickupAt) / 170_000_000.0;
        if (remain <= 0) { pickupAt = 0; return; }
        var frame = ViewfinderFrame.fit(g.guiWidth(), g.guiHeight(), 1, settings.apertureAspect(), true, settings.preferences().uiScale());
        if (frame == null) return;
        var shell = new HandheldCameraLayout(frame);
        g.pose().pushMatrix().translate(shell.x(0), shell.y(0)).scale((shell.x(880) - shell.x(0)) / 880f,
                (shell.y(555) - shell.y(0)) / 555f);
        g.blit(net.minecraft.client.renderer.RenderPipelines.GUI_TEXTURED, com.playerdex.screen.PlayerDexArt.CAMERA_BACK,
                0, 0, 0f, 0f, 880, 555, 880, 555, ((int) (255 * remain) << 24) | 0xFFFFFF);
        g.pose().popMatrix();
    }

    public static void drawPickup(GuiGraphicsExtractor g, CameraSettings settings, int x, int y, int w, double phase) {
        var frame = ViewfinderFrame.fit(g.guiWidth(), g.guiHeight(), 1, settings.apertureAspect(), true, settings.preferences().uiScale());
        if (frame == null) return;
        var shell = new HandheldCameraLayout(frame);
        double smooth = phase * phase * (3 - 2 * phase);
        int left = mix(x, shell.x(0), smooth);
        int top = mix(y, shell.y(0), smooth);
        int right = mix(x + w, shell.x(880), smooth);
        int bottom = mix(y + w * 555 / 880, shell.y(555), smooth);
        int shown = Math.max(1, (int) ((bottom - top) * Math.min(1, .30 + 2 * phase)));
        g.enableScissor(0, 0, g.guiWidth(), Math.clamp(top + shown, 0, g.guiHeight()));
        g.blit(com.playerdex.screen.PlayerDexArt.CAMERA_BACK, left, top, right, bottom, 0, 1, 0, 1);
        g.disableScissor();
    }

    private static int mix(int from, int to, double phase) {
        return (int) Math.round(from + (to - from) * phase);
    }

    private CameraControlLayout controlLayout(GuiGraphicsExtractor graphics, Preview frame, boolean free) {
        var settings = frame.settings;
        return controlGeometry.get(frame.frame, frame.compact, graphics.guiWidth(), graphics.guiHeight(),
                frame.compact == null && settings.hasCameraBody(), settings.preferences().uiScale(), free);
    }

    private void photograph(Minecraft client, GameRenderer renderer, Preview frame) {
        var subjects = TargetSelection.credit(frame.subjects, frame.settings.maxSubjects());
        Request shutter = request;
        request = null;
        if (subjects.isEmpty()) {
            feedback.status(client, emptyReason, System.nanoTime());
            return;
        }
        shutterAt = System.nanoTime();
        var exposure = new Exposure(modeLevel, shutter, frame, subjects, System.currentTimeMillis(), shutterAt);
        if (dex.collectionSettings().uiEffects() && frame.settings.shutterSound()) {
            client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.SPYGLASS_USE, 1.45f, 0.24f));
        }
        pending = exposure;
        try {
            // Read the completed world target immediately before vanilla submits
            // any GUI, including the guide, crosshair, flash, or preview texture.
            Screenshot.takeScreenshot(renderer.mainRenderTarget(), image -> receiveFrame(client, exposure, image));
        } catch (RuntimeException failure) {
            fail(client, exposure, failure);
        }
    }

    private void receiveFrame(Minecraft client, Exposure exposure, NativeImage image) {
        try (image) {
            Preview frame = exposure.preview;
            if (image == null || frame.width != image.getWidth() || frame.height != image.getHeight()) {
                throw new IOException("Photo framebuffer changed size");
            }
            var imageData = PhotoFrame.compose(image, frame.frame, exposure.subjects.getFirst().name(), exposure.time, frame.quality,
                    frame.settings.preferences().look());
            client.execute(() -> save(client, exposure, imageData));
        } catch (IOException | RuntimeException failure) {
            client.execute(() -> fail(client, exposure, failure));
        }
    }

    private void save(Minecraft client, Exposure exposure, PhotoFrame.Composed image) {
        if (pending == exposure && !trackingAllowed(client)) { pending = null; return; }
        if (pending != exposure || client.level != exposure.level) {
            return;
        }
        pending = null;
        var newcomers = exposure.subjects.stream().filter(subject -> !DexStore.ME.equals(subject.uuid())
                && dex.get(subject.uuid()) == null).toList();
        double magnification = exposure.preview.zoom;
        double limit = exposure.preview.settings.maxZoom();
        boolean atLimit = limit > 1 && magnification >= limit - 0.006;
        com.playerdex.data.LocalFiles.submit(() -> {
            photos.add(exposure.subjects, exposure.time, magnification, atLimit, exposure.preview.visibleSubjects,
                    exposure.preview.aspect, image.image(), image.region(), exposure.preview.quality,
                    exposure.preview.settings.preferences().look());
            return true;
        }).whenComplete((ok, failure) -> client.execute(() -> {
            boolean full = failure != null && failure.getCause() instanceof PhotoStore.StorageLimitException;
            if (failure != null && !full) LOGGER.warn("Could not save photo", failure);
            if (client.level == null || client.level != exposure.level) return;
            if (failure != null) {
                String key = full ? "playerdex.storage.full" : "playerdex.camera.error";
                if (active(client)) feedback.status(client, key, System.nanoTime());
                else client.gui.hud.setOverlayMessage(Component.translatable(key), false);
                return;
            }
            savedFeedback(client, exposure, image, newcomers);
        }));
    }

    /** The countdown, and a reminder of settings that change how the next photo turns out. None of this is in the photo. */
    private void drawCaptureNotes(Minecraft client, GuiGraphicsExtractor g, Preview preview, long now) {
        var frame = preview.frame;
        var font = client.font;
        if (timerEnds != 0) {
            String count = com.playerdex.UiText.number(secondsLeft(now));
            float scale = Math.clamp(frame.height() / 40f, 2f, 5f);
            g.pose().pushMatrix().translate(frame.left() + frame.width() / 2f, frame.top() + frame.height() / 6f).scale(scale);
            g.text(font, count, -font.width(count) / 2, 0, 0xFFFFF4DC, true);
            g.pose().popMatrix();
            return;
        }
        var preferences = preview.settings.preferences();
        var notes = new ArrayList<String>();
        if (preferences.look() != com.playerdex.data.PhotoLook.NATURAL) notes.add(preferences.look().label());
        if (preferences.timer() > 0) notes.add(com.playerdex.UiText.get("playerdex.camera.timer_note", com.playerdex.UiText.number(preferences.timer())));
        if (notes.isEmpty() || frame.height() < 60) return;
        String text = com.playerdex.screen.TextFit.ellipsis(font, String.join(" · ", notes), frame.width() - 16);
        int x = frame.left() + 8, y = frame.bottom() - 17;
        g.fill(x - 3, y - 2, x + font.width(text) + 3, y + 10, 0x90151B1F);
        g.text(font, text, x, y, 0xFFF4EEE5, false);
    }

    /** Teaches the mouse controls until the first few photos exist, then stays out of the way. */
    private Component hint(Minecraft client) {
        if (timerEnds != 0) return Component.translatable("playerdex.camera.timer_cancel");
        long taken = dex.lifetimePhotos();
        if (tourSettings != null || taken > 2 || !trackingAllowed(client)) return null;
        if (taken == 0) return Component.translatable(settings().zoomEnabled() ? "playerdex.camera.hint_shoot_zoom" : "playerdex.camera.hint_shoot");
        return controls.cursor().isUnbound()
                ? Component.translatable("playerdex.camera.hint_selfie", client.options.keyTogglePerspective.getTranslatedKeyMessage())
                : Component.translatable("playerdex.camera.hint_buttons", client.options.keyTogglePerspective.getTranslatedKeyMessage(),
                        com.playerdex.screen.Keycaps.name(controls.cursor()));
    }

    private Component savedMessage(Exposure exposure) {
        var bookKey = com.playerdex.PlayerDexClient.bookKeyName();
        if (dex.lifetimePhotos() == 1 && bookKey != null) return Component.translatable("playerdex.camera.saved_first", bookKey);
        var subject = exposure.subjects.getFirst();
        return DexStore.ME.equals(subject.uuid()) ? Component.translatable("playerdex.camera.saved_selfie")
                : Component.translatable("playerdex.camera.saved", subject.name());
    }

    private void savedFeedback(Minecraft client, Exposure exposure, PhotoFrame.Composed image, List<PhotoStore.Subject> newcomers) {
        var connection = client.getConnection();
        for (PhotoStore.Subject subject : exposure.subjects) {
            var info = connection == null ? null : connection.getPlayerInfo(subject.uuid());
            if (!DexStore.ME.equals(subject.uuid())) {
                var skin = info instanceof ResolvedSkinView resolved ? resolved.playerdex$resolvedSkin() : null;
                com.playerdex.PlayerDexClient.observeSavedSubject(client, subject.uuid(), skin);
            }
        }
        if (dex.notificationsEnabled()) {
            for (var subject : newcomers) {
                com.playerdex.PlayerDexClient.newEntryToast(client, subject.uuid(), subject.name());
            }
        }
        if (!active(client)) {
            if (settings().savedMessage()) client.gui.hud.setOverlayMessage(
                    savedMessage(exposure), false);
        } else if (exposure.shutterAt == shutterAt) {
            feedback.saved(client, image, savedMessage(exposure), settings(),
                    dex.collectionSettings().uiEffects(), exposure.shutterAt, System.nanoTime());
        }
    }

    private void fail(Minecraft client, Exposure exposure, Exception failure) {
        if (pending == exposure) {
            pending = null;
            LOGGER.warn("Could not capture PlayerDex frame", failure);
            if (client.level == exposure.level) {
                exit();
                client.gui.hud.setOverlayMessage(Component.translatable("playerdex.capture.failed"), false);
            }
        }
    }

    private record Request(ClientLevel level, long started) {
    }

    private record Point(double x, double y) {
    }

    private record Preview(ViewfinderFrame frame, CompactCameraLayout compact, CameraSettings settings,
                           int width, int height, double zoom, int visibleSubjects,
                           List<TargetSelection.Candidate<PhotoStore.Subject>> subjects, PhotoAspect aspect, PhotoQuality quality) {
        boolean matches(int pixelWidth, int pixelHeight, int scale) {
            return width == pixelWidth && height == pixelHeight && scale == frame.guiScale();
        }
    }

    private record Exposure(ClientLevel level, Request request, Preview preview, List<PhotoStore.Subject> subjects,
                            long time, long shutterAt) {
    }
}
