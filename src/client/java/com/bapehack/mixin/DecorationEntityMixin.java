package com.bapehack.mixin;

import com.bapehack.BapeHackClient;
import com.minecraft.entity.Entity
import net.minecraft.entity.decoration.painting.PaintingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(PaintingEntity.class)
public class DecorationEntityMixin {
    @Inject(method = "canHit", at = @At("HEAD"), cancellable = true)
    private void bh$noPaintingHit(CallbackInfoReturnable<Boolean> cir) {
        if (BapeHackClient.hideEntityEnabled && BapeHackClient.hidePaintings) {
            cir.setReturnValue(false);
        }
    }
}
