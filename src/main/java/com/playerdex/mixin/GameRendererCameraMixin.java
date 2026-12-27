package com.playerdex.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.playerdex.PlayerDexClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import org.spongepowered.asm.mixin.Mixin;

@Mixin(GameRenderer.class)
abstract class GameRendererCameraMixin {
    @WrapMethod(method = "extract")
    private void playerdex$extractCleanFrame(DeltaTracker delta, boolean renderLevel, Operation<Void> original) {
        Minecraft client = Minecraft.getInstance();
        var camera = PlayerDexClient.camera();
        var hud = client.gui.hud;
        boolean cameraFrame = renderLevel && camera != null && camera.active(client);
        boolean hideForPhoto = cameraFrame && !hud.isHidden();
        if (hideForPhoto) {
            hud.toggle();
        }
        try {
            original.call(delta, renderLevel);
            var tour = PlayerDexClient.tour();
            if (tour != null) tour.decorate(client, ((GameRenderer) (Object) this).gameRenderState().guiRenderState);
            if (cameraFrame) {
                // Drop vanilla GUI commands, including popups that F1 can leave
                // visible. Keep the hidden flag for vanilla's hand render.
                try {
                    var gui = ((GameRenderer) (Object) this).gameRenderState().guiRenderState;
                    gui.reset();
                    gui.isHudHidden = true;
                } catch (RuntimeException failure) {
                    camera.disableAfterRenderFailure(failure);
                }
            }
        } finally {
            if (hideForPhoto) {
                hud.toggle();
            }
        }
    }
}
