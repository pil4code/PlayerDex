package com.playerdex.testing.mixin;
import com.playerdex.testing.CameraLoadTest;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
@Mixin(targets="com.playerdex.camera.ViewfinderOverlay", remap=false)
abstract class OverlayTimingMixin {
    @Inject(method="draw",at=@At("HEAD")) private void start(CallbackInfo ci) { CameraLoadTest.start = System.nanoTime(); }
    @Inject(method="draw",at=@At("RETURN")) private void finish(CallbackInfo ci) {
        CameraLoadTest.total += System.nanoTime() - CameraLoadTest.start;
        CameraLoadTest.frames++;
    }
}
