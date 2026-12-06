package com.playerdex.mixin;

import com.playerdex.tracking.ResolvedSkinView;
import net.minecraft.client.multiplayer.PlayerInfo;
import net.minecraft.world.entity.player.PlayerSkin;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PlayerInfo.class)
abstract class PlayerInfoSkinMixin implements ResolvedSkinView {
    @Unique
    private PlayerSkin playerdex$resolvedSkin;

    @Inject(method = "getSkin", at = @At("RETURN"))
    private void playerdex$rememberVanillaResult(CallbackInfoReturnable<PlayerSkin> result) {
        playerdex$resolvedSkin = result.getReturnValue();
    }

    @Override
    public PlayerSkin playerdex$resolvedSkin() {
        return playerdex$resolvedSkin;
    }
}
