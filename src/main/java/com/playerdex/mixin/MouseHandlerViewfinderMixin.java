package com.playerdex.mixin;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.playerdex.PlayerDexClient;
import net.minecraft.client.Minecraft;
import net.minecraft.client.MouseHandler;
import net.minecraft.client.input.MouseButtonInfo;
import net.minecraft.client.player.LocalPlayer;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MouseHandlerViewfinderMixin {
    @WrapOperation(method = "turnPlayer", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/player/LocalPlayer;turn(DD)V"))
    private void playerdex$scaleMouseTurn(LocalPlayer player, double yaw, double pitch, Operation<Void> original) {
        var tour = PlayerDexClient.tour();
        if (tour != null && tour.running()) return;
        var camera = PlayerDexClient.camera();
        double scale = camera == null ? 1 : camera.mouseScale(Minecraft.getInstance());
        original.call(player, yaw * scale, pitch * scale);
    }

    @Inject(method = "onButton", at = @At("HEAD"), cancellable = true)
    private void playerdex$shutter(long window, MouseButtonInfo button, int action, CallbackInfo callback) {
        Minecraft client = Minecraft.getInstance();
        var camera = PlayerDexClient.camera();
        if (window == client.getWindow().handle() && (playerdex$tourRunning() || camera != null && camera.mouseButton(client, button, action))) {
            callback.cancel();
        }
    }

    @Inject(method = "onScroll", at = @At("HEAD"), cancellable = true)
    private void playerdex$viewfinderZoom(long window, double horizontal, double vertical, CallbackInfo callback) {
        Minecraft client = Minecraft.getInstance();
        var camera = PlayerDexClient.camera();
        if (window == client.getWindow().handle() && (playerdex$tourRunning() || vertical != 0 && camera != null
                && (camera.isCursorFree(client) || camera.adjustZoom(client, vertical > 0 ? 1 : -1)))) {
            callback.cancel();
        }
    }

    @org.spongepowered.asm.mixin.Unique
    private static boolean playerdex$tourRunning() {
        var tour = PlayerDexClient.tour();
        return tour != null && tour.running();
    }
}
