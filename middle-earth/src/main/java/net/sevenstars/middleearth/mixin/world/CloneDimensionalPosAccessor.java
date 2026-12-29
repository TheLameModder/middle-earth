package net.sevenstars.middleearth.mixin.world;

import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Reads /clone's package-private position record. */
@Mixin(targets = "net.minecraft.server.command.CloneCommand$DimensionalPos")
public interface CloneDimensionalPosAccessor {
    @Accessor("dimension")
    ServerWorld me$dimension();

    @Accessor("position")
    BlockPos me$position();
}
