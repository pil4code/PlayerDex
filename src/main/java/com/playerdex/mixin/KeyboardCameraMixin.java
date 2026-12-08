package com.playerdex.mixin;

import com.playerdex.PlayerDexClient;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
import org.lwjgl.glfw.GLFW;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(KeyboardHandler.class)
abstract class KeyboardCameraMixin {
    @Inject(method = "keyPress", at = @At("HEAD"), cancellable = true)
    private void playerdex$exitCamera(long window, int action, KeyEvent key, CallbackInfo callback) {
        Minecraft client = Minecraft.getInstance();
        var tour = PlayerDexClient.tour();
        if (tour != null && tour.running() && window == client.getWindow().handle()) {
            if (action == GLFW.GLFW_PRESS && key.key() == GLFW.GLFW_KEY_ESCAPE) tour.abort(client);
            callback.cancel();
            return;
        }
        var camera = PlayerDexClient.camera();
        if (camera != null && client.gui.screen() == null && window == client.getWindow().handle()
                && action == GLFW.GLFW_PRESS && camera.active(client) && camera.openMenuKey(client, key)) {
            callback.cancel();
            return;
        }
        if (camera != null && window == client.getWindow().handle() && camera.active(client)
                && client.gui.screen() == null && key.key() == GLFW.GLFW_KEY_ESCAPE && action == GLFW.GLFW_PRESS && camera.escape()) {
            callback.cancel();
        }
    }
}
