package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.CollisionView;
import net.minecraft.world.World;
import net.sevenstars.middleearth.perf.CollidableEntities;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import java.util.List;

// An "is this space empty?" check skips the world's entity search when it is sure to find nothing; see CollidableEntities
@Mixin(CollisionView.class)
public interface SpaceEmptySkipMixin {
    @WrapOperation(method = "doesNotCollideWithEntities(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Box;)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/CollisionView;getEntityCollisions(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Box;)Ljava/util/List;"),
            require = 1)
    private List<VoxelShape> middleearth$entityCollisions(CollisionView view, Entity self, Box box, Operation<List<VoxelShape>> original) {
        if (view instanceof World world && CollidableEntities.noneToFind(world, self, box)) return List.of();
        return original.call(view, self, box);
    }
}
