package com.playerdex.screen;

import com.playerdex.PlayerDexClient;
import com.playerdex.camera.PlayerCamera;
import com.playerdex.data.DexStore;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.screens.inventory.tooltip.ClientTooltipComponent;
import net.minecraft.client.gui.screens.inventory.tooltip.DefaultTooltipPositioner;

import java.util.List;
import net.minecraft.client.input.InputWithModifiers;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

final class CameraShortcut extends AbstractButton {
    private static final long PICKUP = 400_000_000L;
    private final CameraShortcutLayout layout;
    private final DexStore dex;
    private final boolean forcedHover;
    private long pickedAt;

    CameraShortcut(CameraShortcutLayout layout, DexStore dex, boolean forcedHover) {
        super(layout.bounds().x(), layout.bounds().y(), layout.bounds().width(), layout.bounds().height(),
                Component.translatable("screen.playerdex.take_photos"));
        this.layout = layout;
        this.dex = dex;
        this.forcedHover = forcedHover;
    }

    @Override public boolean isMouseOver(double x, double y) { return visible && active && layout.hit(x, y); }

    @Override public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        return layout.hit(event.x(), event.y()) && super.mouseClicked(event, doubleClick);
    }

    @Override public void onPress(InputWithModifiers input) {
        if (pickedAt != 0) {
            open(true);
        } else if (layout.pocket() && dex.collectionSettings().uiEffects()) {
            pickedAt = System.nanoTime();
        } else {
            open(false);
        }
    }

    boolean pickingUp() { return pickedAt != 0; }

    void tick() {
        if (pickingUp() && System.nanoTime() - pickedAt >= PICKUP) open(true);
    }

    private void open(boolean raised) {
        pickedAt = 0;
        var client = Minecraft.getInstance();
        var camera = PlayerDexClient.camera();
        if (camera != null) camera.openFromBook(client, raised);
    }

    void skip() { if (pickingUp()) open(true); }

    @Override protected void extractContents(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        var area = layout.bounds();
        boolean hover = active && (forcedHover || isFocused() || layout.hit(mouseX, mouseY));
        if (pickingUp()) {
            var body = layout.body();
            double phase = Math.clamp((System.nanoTime() - pickedAt) / (double) PICKUP, 0, 1);
            g.nextStratum();
            g.fill(0, 0, g.guiWidth(), g.guiHeight(), ((int) (235 * phase) << 24) | 0x171D20);
            PlayerCamera.drawPickup(g, dex.cameraSettings(), body.x(), area.y() + 6, body.width(), phase);
            return;
        }
        g.enableScissor(area.x(), area.y(), area.right(), area.bottom());
        if (layout.pocket()) drawPocket(g, hover);
        else drawMini(g, hover);
        g.disableScissor();
        if (hover) {
            var key = PlayerDexClient.cameraKeyName();
            int tipX = area.midX();
            int tipY = layout.placement() == CameraShortcutLayout.Placement.BOTTOM ? area.y() - 4 : area.bottom();
            com.playerdex.compat.GameCompat.tooltip(g, Minecraft.getInstance().font, List.of(new ShortcutTip(getMessage(), key)),
                    tipX, tipY, DefaultTooltipPositioner.INSTANCE);
        }
    }

    private void drawPocket(GuiGraphicsExtractor g, boolean hover) {
        var area = layout.bounds();
        var body = layout.body();
        int unit = layout.unit();
        g.pose().pushMatrix();
        if (layout.placement() == CameraShortcutLayout.Placement.TOP)
            g.pose().translate(0, area.y() + area.bottom()).scale(1f, -1f);
        int lip = body.bottom() - unit * 4;
        int lift = hover && dex.collectionSettings().uiEffects() ? 4 : 0;
        g.pose().pushMatrix();
        if (lift != 0) g.pose().rotateAbout(-0.021f, body.midX(), body.bottom());
        g.blit(PlayerDexArt.CAMERA_BACK, body.x(), body.y() - lift, body.right(), body.bottom() - lift,
                0, 1, 0, .30f);
        g.pose().popMatrix();
        var tabs = PlayerDexArt.texture("camera_pocket_strap");
        BookTheme.sprite(g, tabs, body.x() + unit, lip - unit * 8, unit * 6, unit * 10);
        BookTheme.sprite(g, tabs, body.right() - unit * 7, lip - unit * 8, unit * 6, unit * 10);
        BookTheme.sprite(g, PlayerDexArt.texture("camera_pocket_lip"), area.x(), lip, area.width(), area.bottom() - lip);
        g.pose().popMatrix();
    }

    private void drawMini(GuiGraphicsExtractor g, boolean hover) {
        var area = layout.bounds();
        var body = layout.body();
        BookTheme.sprite(g, PlayerDexArt.texture("camera_pocket_eyelet"), area.x(), area.y(), 7, 9);
        int cordX = area.x() + 3;
        int attachment = Math.min(body.midX(), area.right() - 3);
        g.fill(cordX, area.y() + 6, attachment + 1, area.y() + 8, 0xFF4C342B);
        g.fill(attachment, area.y() + 7, attachment + 2, body.y() + 3, 0xFF4C342B);
        float wiggle = hover && dex.collectionSettings().uiEffects()
                ? (float) (0.065 * Math.sin(System.nanoTime() / 85_000_000.0)) : 0;
        g.pose().pushMatrix().rotateAbout(wiggle, body.midX(), body.y());
        BookTheme.sprite(g, PlayerDexArt.CAMERA, body.x(), body.y(), body.width(), body.height());
        g.pose().popMatrix();
    }

    private record ShortcutTip(Component caption, Component key) implements ClientTooltipComponent {
        @Override public int getWidth(Font font) { return font.width(caption) + 5 + Keycaps.width(font, key); }
        @Override public int getHeight(Font font) { return 11; }

        @Override public void extractText(GuiGraphicsExtractor g, Font font, int x, int y) {
            g.text(font, caption, x, y + 1, 0xFFFFFFFF, true);
            Keycaps.draw(g, font, key, x + font.width(caption) + 5, y, Keycaps.width(font, key));
        }
    }

    @Override protected void updateWidgetNarration(NarrationElementOutput output) { defaultButtonNarrationText(output); }
}
