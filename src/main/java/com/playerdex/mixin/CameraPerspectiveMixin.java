package com.playerdex.mixin;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.playerdex.PlayerDexClient;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Options;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(Options.class)
abstract class CameraPerspectiveMixin {
    @ModifyReturnValue(method = "getCameraType", at = @At("RETURN"))
    private CameraType playerdex$selfiePerspective(CameraType original) {
        var camera = PlayerDexClient.camera();
        // Vanilla still positions and collides the camera. Its saved
        // perspective field is never written by a selfie toggle.
        return camera != null && camera.isSelfie(Minecraft.getInstance()) ? CameraType.THIRD_PERSON_FRONT : original;
    }
}
