package com.bapehack.mixin;

import com.bapehack.BapeHackClient;
import net.minecraft.block.AbstractBannerBlock;
import net.minecraft.block.entity.BlockEntity;
import net.minecraft.client.render.block.entity.BlockEntityRenderDispatcher;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockEntityRenderDispatcher.class)
public class BlockEntityRenderDispatcherMixin {
    @Inject(method = "get", at = @At("HEAD"), cancellable = true)
    private void bh$hideBanners(BlockEntity be, CallbackInfoReturnable<BlockEntityRenderer<BlockEntity>> cir) {
        if (BapeHackClient.hideEntityEnabled && BapeHackClient.hideBanners
                && be.getCachedState().getBlock() instanceof AbstractBannerBlock) {
            cir.setReturnValue(null);
        }
    }
}
