package com.playerdex.screen;

import com.playerdex.data.*;
import com.playerdex.data.CameraPreferences.Option;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import net.minecraft.util.FormattedCharSequence;
import java.util.concurrent.CompletableFuture;

public final class DataScreen extends Screen {
    private final Screen parent;
    private final DexStore dex;
    private final PhotoStore photos;
    private Component status = tr("scanning");
    private Component usageDetails;
    private BookLayout layout;
    private List<FormattedCharSequence> privacy = List.of();
    private int privacyOffset, controlOffset;
    private int maxPrivacyOffset, maxControlOffset;
    private boolean usageRequested;

    public DataScreen(Screen parent, DexStore dex) {
        super(tr("title"));
        this.parent = parent;
        this.dex = dex;
        this.photos = new PhotoStore(dex.folder().resolve("photos"), dex);
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("playerdex.data." + key, args);
    }

    @Override public boolean keyPressed(net.minecraft.client.input.KeyEvent event) {
        return com.playerdex.PlayerDexClient.closeBook(this, event) || super.keyPressed(event);
    }

    /** A restore may have replaced everything since the last look. */
    @Override public void added() { usageRequested = false; }

    @Override protected void init() {
        layout = BookLayout.fit(width, height);
        var controls = layout.body(false);
        var details = layout.body(true);
        var options = new ArrayList<Action>();
        options.add(new Action(tr("STORAGE_CAP", dex.cameraSettings().preferences().label(Option.STORAGE_CAP)), () -> {
            dex.cycleCameraOption(Option.STORAGE_CAP);
            rebuildWidgets();
        }));
        int limit = dex.cameraSettings().maxPhotosPerPlayer();
        options.add(new Action(tr("photo_limit", com.playerdex.UiText.number(limit)), () -> changePhotoLimit(limit)));
        options.add(new Action(Component.translatable("playerdex.backup.title"), () -> minecraft.setScreenAndShow(new BackupScreen(this,
                new DexBackup(dex, photos, com.playerdex.PlayerDexClient.achievements(dex), minecraft.gameDirectory.toPath())))));
        options.add(new Action(tr("folder"), () -> {
            try { com.playerdex.compat.GameCompat.openFolder(dex.folder()); }
            catch (RuntimeException failure) { status = tr("error"); }
        }));
        options.add(new Action(tr("photos"), () -> confirm(minecraft, this, dex, photos, null, false)));
        options.add(new Action(tr("reset"), () -> confirm(minecraft, this, dex, photos, null, true)));
        int slots = controlSlots(controls);
        maxControlOffset = Math.max(0, options.size() - slots);
        controlOffset = Math.min(controlOffset, maxControlOffset);
        for (int i = 0; i < Math.min(slots, options.size() - controlOffset); i++) {
            var action = options.get(i + controlOffset);
            button(action.label(), controls.line(controls.y() + i * 17, 15), action.run());
        }
        var controlFooter = controls.line(controls.bottom() - 15, 15);
        button(Component.translatable("gui.done"), controlFooter.column(0, maxControlOffset > 0 ? 3 : 1, 3), this::onClose);
        if (maxControlOffset > 0) {
            stepButton(controlFooter.column(1, 3, 3), -1, false);
            stepButton(controlFooter.column(2, 3, 3), 1, false);
        }
        var text = new ArrayList<FormattedCharSequence>();
        for (String section : List.of("stored", "skins", "delete")) {
            if (!text.isEmpty()) text.add(FormattedCharSequence.EMPTY);
            text.addAll(font.split(tr("privacy_" + section), Math.max(1, details.width())));
        }
        privacy = List.copyOf(text);
        maxPrivacyOffset = Math.max(0, privacy.size() - privacySlots(details));
        privacyOffset = Math.min(privacyOffset, maxPrivacyOffset);
        if (maxPrivacyOffset > 0) {
            var footer = details.line(details.bottom() - 15, 15);
            stepButton(footer.column(0, 3, 3), -1, true);
            stepButton(footer.column(2, 3, 3), 1, true);
        }
        if (!usageRequested) requestUsage();
    }

    static int nextPhotoLimit(int current) {
        for (int limit : new int[]{10, 20, 40, 60, 100}) if (limit > current) return limit;
        return 10;
    }

    private void changePhotoLimit(int current) {
        int next = nextPhotoLimit(current);
        if (next > current) {
            applyPhotoLimit(next);
            rebuildWidgets();
            return;
        }
        // Lowering the limit deletes photos, so ask first.
        var count = com.playerdex.UiText.number(next);
        minecraft.setScreenAndShow(new SafeConfirmation(this, ok -> {
            if (ok) {
                applyPhotoLimit(next);
                LocalFiles.submit(() -> { photos.applyConfiguredLimit(); return null; })
                        .whenComplete((done, failure) -> minecraft.execute(this::requestUsage));
            }
            minecraft.setScreenAndShow(this);
        }, tr("photo_limit_lower"), tr("photo_limit_confirm", count), tr("photo_limit_lower")));
    }

    private void applyPhotoLimit(int limit) {
        var settings = dex.cameraSettings();
        dex.updateCameraSettings(settings.withLimits(settings.maxPhotoDistance(), limit, settings.savedMessage()));
    }

    static int controlSlots(BookLayout.Rect area) { return Math.max(0, (area.height() - 19) / 17); }
    static int privacySlots(BookLayout.Rect area) { return Math.max(0, (area.height() - 34) / 10); }

    private void requestUsage() {
        usageRequested = true;
        CompletableFuture.supplyAsync(() -> {
            try {
                var photoUsage = photos.usage();
                var skinUsage = new com.playerdex.skin.SkinDisk(dex).usage();
                return new long[]{photoUsage[0], photoUsage[1], skinUsage[0], skinUsage[1]};
            } catch (java.io.IOException | RuntimeException failure) { return null; }
        }).thenAccept(usage -> minecraft.execute(() -> {
            if (usage == null) {
                status = tr("error");
                usageDetails = null;
                return;
            }
            var entries = com.playerdex.UiText.number(dex.entries().size());
            var count = com.playerdex.UiText.number(usage[0]);
            usageDetails = tr("usage", entries, count, com.playerdex.UiText.number(usage[1]),
                    com.playerdex.UiText.number(usage[2]), com.playerdex.UiText.number(usage[3]));
            var totalMiB = com.playerdex.UiText.number(Math.round((usage[1] + (double) usage[3]) / 1048576));
            status = tr("usage_short", entries, count, totalMiB);
        }));
    }

    private Button button(Component caption, BookLayout.Rect area, Runnable action) {
        return addRenderableWidget(BookTheme.button(caption, ignored -> action.run(), area.x(), area.y(), area.width(), area.height()));
    }

    private void stepButton(BookLayout.Rect area, int direction, boolean privacyPage) {
        var b = addRenderableWidget(BookTheme.iconButton(direction < 0 ? UiIcon.UP : UiIcon.DOWN,
                () -> scroll(direction * 3, privacyPage), area));
        b.setTooltip(Tooltip.create(Component.translatable(direction < 0 ? "playerdex.ui.previous_page" : "playerdex.ui.next_page")));
        int offset = privacyPage ? privacyOffset : controlOffset;
        b.active = direction < 0 ? offset > 0 : offset < (privacyPage ? maxPrivacyOffset : maxControlOffset);
    }

    private void scroll(int direction, boolean privacyPage) {
        int offset = privacyPage ? privacyOffset : controlOffset;
        int next = Math.clamp(offset + direction, 0, privacyPage ? maxPrivacyOffset : maxControlOffset);
        if (next == offset) return;
        if (privacyPage) privacyOffset = next;
        else controlOffset = next;
        rebuildWidgets();
    }

    @Override public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (vertical == 0 || !layout.cover().contains(x, y)) return super.mouseScrolled(x, y, horizontal, vertical);
        scroll(vertical < 0 ? 2 : -2, layout.right().contains(x, y));
        return true;
    }

    public static void confirm(net.minecraft.client.Minecraft client, Screen parent, DexStore dex, PhotoStore photos,
                               UUID owner, boolean forget) {
        String action = owner != null ? "entry" : forget ? "reset" : "photos";
        client.setScreenAndShow(new SafeConfirmation(parent, ok -> {
            client.setScreenAndShow(parent);
            if (ok) LocalFiles.submit(() -> photos.clear(owner, forget))
                    .whenComplete((success, failure) -> client.execute(() -> {
                        if (failure != null || !Boolean.TRUE.equals(success)) client.gui.hud.getChat().addClientSystemMessage(tr("error"));
                        if (client.gui.screen() == parent && parent instanceof DataScreen data) data.requestUsage();
                    }));
        }, tr(action), tr(action + "_confirm"), tr(action)));
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        BookTheme.book(g, layout);
        var left = layout.left();
        var right = layout.right();
        var details = layout.body(true);
        TextFit.draw(g, font, title, left.line(left.y(), 12), false, BookTheme.INK, x, y);
        TextFit.draw(g, font, tr("privacy_heading"), right.line(right.y(), 12), false, BookTheme.INK, x, y);
        var usageLine = details.line(details.y(), 12);
        TextFit.draw(g, font, status, usageLine, false, BookTheme.MUTED, x, y);
        if (usageDetails != null && usageLine.contains(x, y)) g.setTooltipForNextFrame(usageDetails, x, y);
        for (int i = 0; i < Math.min(privacySlots(details), privacy.size() - privacyOffset); i++) {
            g.text(font, privacy.get(privacyOffset + i), details.x(), details.y() + 15 + i * 10, BookTheme.INK, false);
        }
        super.extractRenderState(g, x, y, delta);
    }

    private record Action(Component label, Runnable run) {}

    @Override public boolean isPauseScreen() { return false; }
    @Override public void onClose() { minecraft.setScreenAndShow(parent); }
}
