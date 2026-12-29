package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.World;
import net.sevenstars.middleearth.perf.collision.BlockShapeCache;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/**
 * The block part of an entity's movement collisions (its main move and its step-up check) comes from the entity's kept
 * block shapes where BlockShapeCache can answer; other entities and the world border are added by vanilla as before.
 */
@Mixin(Entity.class)
public abstract class BlockShapeCacheMixin implements BlockShapeCache.Holder {
    @Unique
    private BlockShapeCache.Slots middleearth$blockShapes;

    @WrapOperation(method = "findCollisionsForMovement", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/World;getBlockCollisions(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Box;)Ljava/lang/Iterable;"))
    private static Iterable<VoxelShape> middleearth$keptBlockShapes(World world, Entity entity, Box box, Operation<Iterable<VoxelShape>> original) {
        Iterable<VoxelShape> kept = BlockShapeCache.lookup(world, entity, box);
        if (kept == null) return original.call(world, entity, box);
        return BlockShapeCache.CHECK ? BlockShapeCache.checked(kept, original.call(world, entity, box), box) : kept;
    }

    @Override
    public BlockShapeCache.Slots middleearth$blockShapes() {
        return middleearth$blockShapes;
    }

    @Override
    public void middleearth$setBlockShapes(BlockShapeCache.Slots slots) {
        middleearth$blockShapes = slots;
    }
}
