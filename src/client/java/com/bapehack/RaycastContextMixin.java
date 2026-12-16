package com.bapehack.mixin;

import com.bapehack.BapeHackClient;
import net.minecraft.block.AbstractBannerBlock;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.RaycastContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(RaycastContext.class)
public class RaycastContextMixin {
    @Inject(method = "getBlockShape", at = @At("HEAD"), cancellable = true)
    private void bh$swingThrough(BlockState state, BlockView world, BlockPos pos,
                                 CallbackInfoReturnable<VoxelShape> cir) {
        if (BapeHackClient.swingScan && BapeHackClient.isSwingBlock(state)) {
            cir.setReturnValue(VoxelShapes.empty());
        } else if (BapeHackClient.hideEntityEnabled && BapeHackClient.hideBanners
                && state.getBlock() instanceof AbstractBannerBlock) {
            cir.setReturnValue(VoxelShapes.empty());
        }
    }
}
