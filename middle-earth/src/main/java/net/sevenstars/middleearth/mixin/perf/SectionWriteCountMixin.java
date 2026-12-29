package net.sevenstars.middleearth.mixin.perf;

import net.minecraft.block.BlockState;
import net.minecraft.world.chunk.ChunkSection;
import net.sevenstars.middleearth.perf.collision.SectionWrites;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Counts each chunk section's block writes, so kept block shapes can tell whether a section changed (BlockShapeCache). */
@Mixin(ChunkSection.class)
public abstract class SectionWriteCountMixin implements SectionWrites {
    @Unique
    private int middleearth$writes;

    // passes the state through untouched: a plain argument hook, so the count costs no allocation on worldgen's hot path
    @ModifyVariable(method = "setBlockState(IIILnet/minecraft/block/BlockState;Z)Lnet/minecraft/block/BlockState;", at = @At("HEAD"),
            argsOnly = true, require = 1)
    private BlockState middleearth$countWrite(BlockState state) {
        middleearth$writes++;
        return state;
    }

    @Override
    public int middleearth$writes() {
        return middleearth$writes;
    }
}
