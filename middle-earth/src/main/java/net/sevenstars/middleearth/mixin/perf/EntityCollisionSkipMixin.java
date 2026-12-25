package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;
import net.sevenstars.middleearth.perf.CollidableEntities;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import java.util.List;

// A move skips the world's entity search when it is sure to find nothing; see CollidableEntities
@Mixin(Entity.class)
public abstract class EntityCollisionSkipMixin {
    @WrapOperation(method = "adjustMovementForCollisions(Lnet/minecraft/util/math/Vec3d;)Lnet/minecraft/util/math/Vec3d;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getEntityCollisions(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Box;)Ljava/util/List;"),
            require = 1)
    private List<VoxelShape> middleearth$entityCollisions(World world, Entity self, Box box, Operation<List<VoxelShape>> original) {
        if (CollidableEntities.noneToFind(world, self, box)) return List.of();
        return original.call(world, self, box);
    }
}
