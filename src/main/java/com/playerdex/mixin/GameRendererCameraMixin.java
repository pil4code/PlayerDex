package com.playerdex.mixin;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.playerdex.PlayerDexClient;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.ProjectionMatrixBuffer;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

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

    @WrapOperation(method = "renderLevel", at = @At(value = "INVOKE", ordinal = 0,
            target = "Lnet/minecraft/client/renderer/ProjectionMatrixBuffer;getBuffer(Lorg/joml/Matrix4f;)Lcom/mojang/blaze3d/buffers/GpuBufferSlice;"))
    private GpuBufferSlice playerdex$preparePhoto(ProjectionMatrixBuffer buffer, Matrix4f projection,
                                                  Operation<GpuBufferSlice> original) {
        var camera = PlayerDexClient.camera();
        if (camera != null) {
            try { camera.prepare(Minecraft.getInstance(), (GameRenderer) (Object) this, projection); } catch (RuntimeException failure) { camera.disableAfterRenderFailure(failure); }
        }
        return original.call(buffer, projection);
    }

    @Inject(method = "render", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/gui/render/GuiRenderer;render()V"))
    private void playerdex$capturePhoto(DeltaTracker delta, boolean renderLevel, CallbackInfo callback) {
        var camera = PlayerDexClient.camera();
        if (camera != null) {
            try { camera.beforeGui(Minecraft.getInstance(), (GameRenderer) (Object) this, renderLevel); } catch (RuntimeException failure) { camera.disableAfterRenderFailure(failure); }
        }
    }

    @Inject(method = "render", at = @At("TAIL"))
    private void playerdex$tourFrame(DeltaTracker delta, boolean level, CallbackInfo callback) {
        var tour = PlayerDexClient.tour();
        if (tour != null && tour.running()) {
            tour.rendered(Minecraft.getInstance(), ((GameRenderer) (Object) this).mainRenderTarget());
        }
    }
}
