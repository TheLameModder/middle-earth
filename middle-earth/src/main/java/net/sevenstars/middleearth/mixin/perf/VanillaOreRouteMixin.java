package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.Feature;
import net.sevenstars.middleearth.features.generation.gen.FeatureRegistryME;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Vanilla ore features (the stone, dirt, gravel and coal blobs every biome lists) run through FastOreFeature, which
 * makes the same random calls and places the same blocks without vanilla's per-vein sets and positions.
 */
@Mixin(ConfiguredFeature.class)
public abstract class VanillaOreRouteMixin {
    @ModifyExpressionValue(method = "generate", at = @At(value = "FIELD", target = "Lnet/minecraft/world/gen/feature/ConfiguredFeature;feature:Lnet/minecraft/world/gen/feature/Feature;"), require = 1)
    private Feature<?> middleearth$fastOre(Feature<?> feature) {
        return feature == Feature.ORE ? FeatureRegistryME.FAST_ORE : feature;
    }
}
