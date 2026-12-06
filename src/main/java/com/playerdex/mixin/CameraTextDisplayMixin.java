package com.playerdex.mixin;

import com.playerdex.PlayerDexClient;
import net.minecraft.client.Minecraft;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.renderer.entity.DisplayRenderer$TextDisplayRenderer")
abstract class CameraTextDisplayMixin {
    @Inject(method = "submitInner(Lnet/minecraft/client/renderer/entity/state/TextDisplayEntityRenderState;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;IF)V",
            at = @At("HEAD"), cancellable = true)
    private void playerdex$hideTextDisplay(CallbackInfo callback) {
        var camera = PlayerDexClient.camera();
        if (camera != null && camera.hidesLabel(Minecraft.getInstance(), false)) {
            callback.cancel();
        }
    }
}
