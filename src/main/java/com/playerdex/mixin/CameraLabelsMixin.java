package com.playerdex.mixin;

import com.mojang.blaze3d.vertex.PoseStack;
import com.playerdex.PlayerDexClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(EntityRenderer.class)
abstract class CameraLabelsMixin {
    @Inject(method = "submitNameDisplay(Lnet/minecraft/client/renderer/entity/state/EntityRenderState;"
            + "Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/SubmitNodeCollector;"
            + "Lnet/minecraft/client/renderer/state/level/CameraRenderState;I)V", at = @At("HEAD"), cancellable = true)
    private void playerdex$hideLabel(EntityRenderState state, PoseStack pose, SubmitNodeCollector collector,
                                    CameraRenderState renderState, int offset, CallbackInfo callback) {
        var client = Minecraft.getInstance();
        var camera = PlayerDexClient.camera();
        if (camera != null && camera.hidesLabel(client, state instanceof AvatarRenderState avatar
                && ((client.player != null && avatar.id == client.player.getId())
                    || (client.level != null && client.level.getEntity(avatar.id) instanceof AbstractClientPlayer)))) {
            callback.cancel();
        }
    }
}
