package net.sevenstars.middleearth.mixin.ruins;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.structure.pool.StructurePoolBasedGenerator;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.random.Random;
import net.sevenstars.middleearth.features.generation.placement.SitedJigsaw;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

// A SitedJigsaw with a fixed rotation turns its start piece that way; every other jigsaw rolls its turn as vanilla does.
// The roll is made in generate's own body, before the piece-laying lambda, so the rotation set around the call is seen
@Mixin(StructurePoolBasedGenerator.class)
public abstract class JigsawStartRotationMixin {
    @WrapOperation(method = "generate(Lnet/minecraft/world/gen/structure/Structure$Context;Lnet/minecraft/registry/entry/RegistryEntry;Ljava/util/Optional;ILnet/minecraft/util/math/BlockPos;ZLjava/util/Optional;Lnet/minecraft/world/gen/structure/JigsawStructure$MaxDistanceFromCenter;Lnet/minecraft/structure/pool/alias/StructurePoolAliasLookup;Lnet/minecraft/world/gen/structure/DimensionPadding;Lnet/minecraft/structure/StructureLiquidSettings;)Ljava/util/Optional;",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/util/BlockRotation;random(Lnet/minecraft/util/math/random/Random;)Lnet/minecraft/util/BlockRotation;"), require = 1)
    private static BlockRotation middleearth$fixedRotation(Random random, Operation<BlockRotation> original) {
        BlockRotation fixed = SitedJigsaw.fixedRotation();
        return fixed != null ? fixed : original.call(random);
    }
}
