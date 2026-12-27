package com.playerdex.mixin;

import com.mojang.blaze3d.platform.InputConstants;
import com.playerdex.PlayerDexClient;
import net.minecraft.client.KeyboardHandler;
import net.minecraft.client.Minecraft;
import net.minecraft.client.input.KeyEvent;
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
            if (action == InputConstants.PRESS && key.key() == InputConstants.KEY_ESCAPE) tour.abort(client);
            callback.cancel();
            return;
        }
        var camera = PlayerDexClient.camera();
        if (camera != null && client.gui.screen() == null && window == client.getWindow().handle()
                && action == InputConstants.PRESS && camera.active(client) && camera.openMenuKey(client, key)) {
            callback.cancel();
            return;
        }
        if (camera != null && window == client.getWindow().handle() && camera.active(client)
                && client.gui.screen() == null && key.key() == InputConstants.KEY_ESCAPE && action == InputConstants.PRESS && camera.escape()) {
            callback.cancel();
        }
    }
}
