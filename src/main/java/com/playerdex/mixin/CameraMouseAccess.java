package com.playerdex.mixin;

import net.minecraft.client.MouseHandler;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(MouseHandler.class)
public interface CameraMouseAccess {
    @Accessor("accumulatedDX")
    void playerdex$setDeltaX(double delta);

    @Accessor("accumulatedDY")
    void playerdex$setDeltaY(double delta);

    @Accessor("ignoreFirstMove")
    void playerdex$ignoreFirstMove(boolean ignore);
}
