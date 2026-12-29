package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.entity.LivingEntity;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.registry.tag.TagKey;
import net.sevenstars.middleearth.perf.StateFlags;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Whether an entity stands in something climbable is read from the answer kept on the block state (StateFlags) rather
 * than the tag set. Every living entity in a crowd asks this of each neighbour it might push, every tick.
 */
@Mixin(LivingEntity.class)
public abstract class ClimbableFlagMixin {
    @WrapOperation(method = "isClimbing", require = 1, at = @At(value = "INVOKE",
            target = "Lnet/minecraft/block/BlockState;isIn(Lnet/minecraft/registry/tag/TagKey;)Z"))
    private boolean middleearth$keptClimbable(BlockState state, TagKey<Block> tag, Operation<Boolean> original) {
        return tag == BlockTags.CLIMBABLE ? StateFlags.isClimbable(state) : original.call(state, tag);
    }
}
