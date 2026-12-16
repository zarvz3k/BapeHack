package com.bapehack.mixin;

import com.bapehack.BapeHackClient;
import net.minecraft.entity.decoration.AbstractDecorationEntity;
import net.minecraft.entity.decoration.painting.PaintingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AbstractDecorationEntity.class)
public class DecorationEntityMixin {
    @Inject(method = "canHit", at = @At("HEAD"), cancellable = true)
    private void bh$noPaintingHit(CallbackInfoReturnable<Boolean> cir) {
        if (BapeHackClient.hideEntityEnabled && BapeHackClient.hidePaintings
                && (Object) this instanceof PaintingEntity) {
            cir.setReturnValue(false);
        }
    }
}
