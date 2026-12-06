package com.playerdex.screen;

import com.playerdex.PlayerDexClient;
import com.playerdex.skin.SkinFetchQueue;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

final class SkinSettingsScreen extends Screen {
    private final Screen parent;
    private SkinFetchQueue.Progress displayed;
    private Button fetch;

    SkinSettingsScreen(Screen parent) {
        super(Component.translatable("playerdex.skin.title"));
        this.parent = parent;
    }

    static void startFrom(net.minecraft.client.Minecraft client, Screen parent) {
        PlayerDexClient.skinFetch().start();
        client.setScreenAndShow(new SkinSettingsScreen(parent));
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
        TextFit.draw(g, font, SkinStatus.label(displayed), new BookLayout.Rect(8, height / 2 + 15, width - 16, 15),
                true, 0xFFFFFFFF, x, y);
    }
    @Override public void onClose() { minecraft.setScreenAndShow(parent); }
}
