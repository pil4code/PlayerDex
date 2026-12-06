package com.playerdex.testing.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(MouseHandler.class)
abstract class MouseGrabTestMixin {
    // Keep the automated local world from moving or grabbing the desktop cursor.
    @Inject(method = "grabMouse", at = @At("HEAD"), cancellable = true)
    private void playerdexTest$skipDesktopMouseGrab(CallbackInfo callback) {
        callback.cancel();
    }
}
