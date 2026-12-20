package com.bapehack.mixin;

import com.bapehack.BapeHackClient;
import net.minecraft.entity.Entity;
import net.minecraft.entity.decoration.painting.PaintingEntity;
import net.minecraft.entity.projectile.ProjectileUtil;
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
    private static Predicate<Entity> bh$skipPaintings(Predicate<Entity> original) {
        if (!BapeHackClient.hideEntityEnabled || !BapeHackClient.hidePaintings) return original;

        return original.and(e -> !(e instanceof PaintingEntity) || !e.getWorld().isClient);
    }
}
