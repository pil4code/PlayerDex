package com.playerdex.screen;

import com.playerdex.tracking.ResolvedSkinView;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.PlayerFaceExtractor;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.resources.DefaultPlayerSkin;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.PlayerSkin;

import java.util.UUID;

final class ProfileBookmark extends Button {
    private final boolean selected;
    ProfileBookmark(BookLayout.Rect r, OnPress action, boolean selected) {
        super(r.x(), r.y(), r.width(), r.height(), Component.translatable("playerdex.profile.bookmark"), action, DEFAULT_NARRATION);
        this.selected = selected;
        active = !selected;
        setTooltip(Tooltip.create(getMessage()));
    }

    static PlayerSkin localSkin(Minecraft client) {
        UUID id = client.player == null ? com.playerdex.data.DexStore.ME : client.player.getUUID();
        var connection = client.getConnection();
        var info = connection == null ? null : connection.getPlayerInfo(id);
        var skin = info instanceof ResolvedSkinView view ? view.playerdex$resolvedSkin() : null;
        return skin == null ? DefaultPlayerSkin.get(id) : skin;
    }

    @Override protected void extractContents(GuiGraphicsExtractor g, int x, int y, float delta) {
        boolean raised = selected || isHoveredOrFocused();
        var asset = PlayerDexArt.texture(raised ? "profile_pennant_active" : "profile_pennant");
        int w = getWidth();
        BookTheme.sprite(g, asset, getX(), getY(), w, getHeight() + 1);
        int head = Math.min(10, w - 5);
        if (head > 2) PlayerFaceExtractor.extractRenderState(g, localSkin(Minecraft.getInstance()),
                getX() + (w - head) / 2, getY() + 3, head);
    }
}
