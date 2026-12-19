package com.bapehack.mixin;

import com.bapehack.BapeHackClient;
import net.minecraft.client.gui.screen.ingame.HandledScreen;
import net.minecraft.screen.slot.Slot;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(HandledScreen.class)
public class HandledScreenMixin {
    @Shadow
    protected Slot focusedSlot;

    @Inject(method = "mouseClicked", at = @At("HEAD"), cancellable = true)
    private void bh$armorHover(double mx, double my, int button, CallbackInfoReturnable<Boolean> cir) {
        if (button == 0 && BapeHackClient.armorHoverClick(this.focusedSlot)) {
            cir.setReturnValue(true);
        }
    }
}
