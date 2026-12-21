    package com.bapehack.mixin;

import com.bapehack.BapeHackClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.painting.PaintingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
import net.minecraft.entity.FallingBlockEntity)
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.function.Predicate;

@Mixin(ProjectileUtil.class)
public class ProjectileUtilMixin {

    @ModifyVariable(
            method = "raycast(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Vec3d;Lnet/minecraft/util/math/Box;Ljava/util/function/Predicate;D)Lnet/minecraft/util/hit/EntityHitResult;",
            at = @At("HEAD"),
            argsOnly = true
    )
    private static Predicate<Entity> bh$skipEntities(Predicate<Entity> original) {
        return original.and(e -> {
            if (!e.getWorld().isClient) return true;

            if (e instanceof PaintingEntity) {
                return !(BapeHackClient.hideEntityEnabled && BapeHackClient.noPaintingHit);
            }

            if (e instanceof FallingBlockEntity) {
                return !(BapeHackClient.hideEntityEnabled && BapeHackClient.noSandHit);
            }

            if (e instanceof PlayerEntity) {
                return !BapeHackClient.placeThroughActive();
            }

            return true;
        });
    }
}
