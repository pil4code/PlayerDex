package com.playerdex.screen;

import com.playerdex.data.*;
import com.playerdex.data.CameraPreferences.Option;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.*;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

public final class DataScreen extends Screen {
    private final Screen parent;
    private final DexStore dex;
    private final PhotoStore photos;
    private Component status = tr("scanning");
    private int row;

    public DataScreen(Screen parent, DexStore dex) {
        super(tr("title"));
        this.parent = parent;
        this.dex = dex;
        this.photos = new PhotoStore(dex.folder().resolve("photos"), dex);
    }

    private static Component tr(String key, Object... args) {
        return Component.translatable("playerdex.data." + key, args);
    }

    @Override protected void init() {
        row = Math.max(21, height / 2 - 90);
        for (var option : new Option[]{Option.SCOPE, Option.PAUSED, Option.STORAGE_CAP, Option.TIPS}) {
            add(tr(option.name(), dex.cameraSettings().preferences().label(option)), () -> {
                dex.cycleCameraOption(option);
                rebuildWidgets();
            });
        }
        add(tr("tips_again"), () -> {
            var pref = dex.cameraSettings().preferences();
            dex.updateCameraPreferences(pref.with(Option.TIPS,"on").with(Option.TIP_SEEN,"off"));
            status = tr("tips_ready");
        });
        add(tr("folder"), () -> {
            try { Util.getPlatform().openPath(dex.folder()); }
            catch (RuntimeException failure) { status = tr("error"); }
        });
        add(Component.translatable("playerdex.skin.now"), () -> SkinSettingsScreen.startFrom(minecraft, this, dex));
        add(tr("photos"), () -> confirm(minecraft, this, dex, photos, null, false));
        add(tr("reset"), () -> confirm(minecraft, this, dex, photos, null, true));
        add(Component.translatable("gui.done"), this::onClose);
        CompletableFuture.supplyAsync(() -> {
            try {
                var photoUsage = photos.usage();
                var skinUsage = new com.playerdex.skin.SkinDisk(dex).usage();
                return new long[]{photoUsage[0], photoUsage[1], skinUsage[0], skinUsage[1]};
            } catch (Exception failure) { return null; }
        }).thenAccept(usage -> minecraft.execute(() -> {
            status = usage == null ? tr("error") : tr("usage", com.playerdex.UiText.number(dex.entries().size()),
                    com.playerdex.UiText.number(usage[0]), com.playerdex.UiText.number(usage[1]),
                    com.playerdex.UiText.number(usage[2]), com.playerdex.UiText.number(usage[3]));
        }));
    }

    public static void confirm(net.minecraft.client.Minecraft client, Screen parent, DexStore dex, PhotoStore photos,
                               UUID owner, boolean forget) {
        String action = owner != null ? "entry" : forget ? "reset" : "photos";
        client.setScreenAndShow(new ConfirmScreen(ok -> {
            client.setScreenAndShow(parent);
            if (ok) LocalFiles.submit(() -> photos.clear(owner, forget))
                    .whenComplete((success, failure) -> client.execute(() -> {
                        if (failure != null || !Boolean.TRUE.equals(success)) client.gui.hud.getChat().addClientSystemMessage(tr("error"));
                        if (client.gui.screen() == parent) client.setScreenAndShow(parent);
                    }));
        }, tr(action), tr(action + "_confirm"), tr(action), Component.translatable("gui.cancel")));
    }

    private void add(Component text, Runnable action) {
        addRenderableWidget(Button.builder(text, button -> action.run()).bounds(width / 2 - 100, row, 200, 16).build());
        row += 17;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        super.extractRenderState(g,x,y,delta);
        g.centeredText(font, status, width/2, Math.max(2, height/2 - 101), 0xFFFFFFFF);
        int privacyY = row + 2;
        for (var line : font.split(tr("privacy"), width - 22)) {
            g.text(font, line, (width - font.width(line)) / 2, privacyY, 0xFFFFFFFF, false);
            privacyY += 9;
        }
    }
    @Override public void onClose() { minecraft.setScreenAndShow(parent); }
}
