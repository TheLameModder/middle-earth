package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.sevenstars.middleearth.perf.FeatureBiomeWalk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Slice;

import java.util.Set;
import java.util.function.Consumer;
import java.util.stream.Stream;

/**
 * The biomes feature placement gathers from the chunks around it, walked without a set and a lambda per section. The
 * slice keeps to the chunk stream: the method streams its placed features later with another forEach.
 */
@Mixin(ChunkGenerator.class)
public abstract class FeatureBiomeWalkMixin {
    @WrapOperation(method = "generateFeatures", at = @At(value = "INVOKE", target = "Ljava/util/stream/Stream;forEach(Ljava/util/function/Consumer;)V"),
            slice = @Slice(from = @At(value = "INVOKE", target = "Lnet/minecraft/util/math/ChunkPos;stream(Lnet/minecraft/util/math/ChunkPos;I)Ljava/util/stream/Stream;"),
                    to = @At(value = "INVOKE", target = "Ljava/util/Set;retainAll(Ljava/util/Collection;)Z")),
            require = 1, allow = 1)
    private void middleearth$walkBiomes(Stream<ChunkPos> around, Consumer<ChunkPos> perChunk, Operation<Void> original,
                                        @Local(argsOnly = true) StructureWorldAccess world, @Local Set<Object> biomes) {
        FeatureBiomeWalk walker = FeatureBiomeWalk.start(world, biomes);
        try {
            original.call(around, walker);
        } finally {
            FeatureBiomeWalk.release(walker);
        }
    }
}
