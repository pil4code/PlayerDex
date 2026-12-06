package com.playerdex.screen;

import com.playerdex.PlayerDexClient;
import com.playerdex.data.CameraPreferences.Option;
import com.playerdex.data.DexStore;
import com.playerdex.skin.SkinFetchQueue;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class SkinSettingsScreen extends Screen {
    private final Screen parent;
    private final DexStore dex;
    private SkinFetchQueue.Progress displayed;
    private Button fetch;

    SkinSettingsScreen(Screen parent, DexStore dex) {
        super(Component.translatable("playerdex.skin.title"));
        this.parent = parent;
        this.dex = dex;
    }

    static void startFrom(net.minecraft.client.Minecraft client, Screen parent, DexStore dex) {
        PlayerDexClient.skinFetch().start();
        client.setScreenAndShow(new SkinSettingsScreen(parent, dex));
    }

    @Override protected void init() {
        var queue = PlayerDexClient.skinFetch();
        int y = height / 2 - 29;
        fetch = addRenderableWidget(Button.builder(Component.empty(), b -> {
            if (queue.progress().running()) queue.cancel(); else queue.start();
            update();
        }).bounds(width / 2 - 110, y + 24, 220, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
                .bounds(width / 2 - 55, y + 62, 110, 20).build());
        update();
    }

    private void update() {
        var queue = PlayerDexClient.skinFetch();
        displayed = queue.progress();
        fetch.setMessage(Component.translatable(displayed.running() ? "gui.cancel" : "playerdex.skin.now"));
        fetch.active = true;
    }

    @Override public void tick() {
        if (!PlayerDexClient.skinFetch().progress().equals(displayed)) update();
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        super.extractRenderState(g, x, y, delta);
        g.centeredText(font, title, width / 2, height / 2 - 46, 0xFFFFFFFF);
        g.centeredText(font, Component.translatable("playerdex.skin.status." + displayed.state().name(),
                com.playerdex.UiText.number(displayed.done()), com.playerdex.UiText.number(displayed.total()), String.format(com.playerdex.UiText.locale(), "%.1f", displayed.speed()), displayed.unavailable()),
                width / 2, height / 2 + 20, 0xFFFFFFFF);
    }
    @Override public void onClose() { minecraft.setScreenAndShow(parent); }
}
