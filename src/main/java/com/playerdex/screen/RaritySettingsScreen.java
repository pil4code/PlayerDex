package com.playerdex.screen;

import com.playerdex.data.DexStore;
import com.playerdex.data.LocalFiles;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Util;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class RaritySettingsScreen extends Screen {
    private static final net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId EXPORT_TOAST =
            new net.minecraft.client.gui.components.toasts.SystemToast.SystemToastId();
    private final Screen parent;
    private final DexStore dex;
    private Component status = Component.empty();
    private int index;
    private int y;
    private int step;

    RaritySettingsScreen(Screen parent, DexStore dex) {
        super(Component.translatable("playerdex.rarity.list"));
        this.parent = parent;
        this.dex = dex;
    }

    @Override protected void init() {
        var list = dex.rarityList();
        var rules = list.rules();
        var options = new ArrayList<String>();
        var ids = rules.pins().keySet().stream().sorted().toList();
        ids.forEach(id -> {
            var entry = dex.get(id);
            options.add(entry == null ? id.toString() : entry.username());
        });
        var pending = rules.pendingNames().keySet().stream().sorted().toList();
        options.addAll(pending);
        index = Math.min(index, Math.max(0, options.size() - 1));
        step = Math.clamp((height - 46) / 6, 14, 21);
        y = Math.max(24, (height - step * 6) / 2);
        add(Component.translatable("playerdex.rarity.open"), () -> Util.getPlatform().openPath(list.path()));
        add(Component.translatable("playerdex.rarity.export"), () -> run(() -> {
            var target = list.export();
            minecraft.execute(() -> net.minecraft.client.gui.components.toasts.SystemToast.add(minecraft.gui.toastManager(),
                    EXPORT_TOAST, Component.translatable("playerdex.rarity.export"), Component.literal(target.toString())));
            return null;
        }));
        add(Component.translatable("playerdex.rarity.reload"), () -> run(() -> { list.reload(); return null; }));
        add(options.isEmpty() ? Component.translatable("playerdex.rarity.empty") : Component.literal(options.get(index)),
                () -> { index = (index + 1) % options.size(); rebuildWidgets(); }).active = !options.isEmpty();
        add(Component.translatable("playerdex.rarity.remove"), () -> {
            int choice = index;
            run(() -> {
                if (choice < ids.size()) list.set(ids.get(choice), "", null);
                else list.removePending(pending.get(choice - ids.size()));
                return null;
            });
        }).active = !options.isEmpty();
        add(Component.translatable("gui.done"), this::onClose);
    }

    private void run(java.util.concurrent.Callable<Void> work) {
        LocalFiles.submit(work).whenComplete((result, failure) -> minecraft.execute(() -> {
            status = failure == null ? Component.translatable("playerdex.rarity.updated")
                    : Component.translatable("playerdex.rarity.error", failure.getCause().getMessage());
            if (minecraft.gui.screen() == this) rebuildWidgets();
        }));
    }

    private Button add(Component label, Runnable action) {
        var button = addRenderableWidget(Button.builder(label, b -> action.run()).bounds(width / 2 - 100, y, 200, step - 1).build());
        y += step;
        return button;
    }

    @Override public void extractRenderState(GuiGraphicsExtractor g, int x, int y, float delta) {
        super.extractRenderState(g, x, y, delta);
        g.centeredText(font, title, width / 2, 10, 0xFFFFFFFF);
        g.centeredText(font, status, width / 2, y + 5, 0xFFFFFFFF);
    }

    @Override public void onClose() { minecraft.setScreenAndShow(parent); }
}
