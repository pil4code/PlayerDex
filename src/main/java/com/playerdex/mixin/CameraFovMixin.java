package com.playerdex.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.playerdex.PlayerDexClient;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Camera.class)
abstract class CameraFovMixin {
    @WrapOperation(method = "calculateFov", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;modifyFovBasedOnDeathOrFluid(FF)F"))
    private float playerdex$rememberNormalFov(Camera camera, float partialTick, float fov, Operation<Float> original) {
        float baseline = original.call(camera, partialTick, fov);
        var viewfinder = PlayerDexClient.camera();
        if (viewfinder != null && camera == Minecraft.getInstance().gameRenderer.mainCamera()) {
            viewfinder.observeBaseFov(baseline);
        }
        return baseline;
    }

    @WrapOperation(method = "update", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/Camera;calculateFov(F)F"))
    private float playerdex$applyCameraZoom(Camera camera, float partialTick, Operation<Float> original) {
        float normalFov = original.call(camera, partialTick);
        var client = Minecraft.getInstance();
        var viewfinder = PlayerDexClient.camera();
        if (viewfinder == null || camera != client.gameRenderer.mainCamera() || camera.isPanoramicMode()) {
            return normalFov;
        }
        // Set the frame's camera FOV before terrain, entities, and shader
        // renderers read it. Sodium can cache the projection before the GPU upload.
        try {
            return viewfinder.renderFov(client, normalFov);
        } catch (RuntimeException failure) {
            viewfinder.disableAfterRenderFailure(failure);
            return normalFov;
        }
    }
}
