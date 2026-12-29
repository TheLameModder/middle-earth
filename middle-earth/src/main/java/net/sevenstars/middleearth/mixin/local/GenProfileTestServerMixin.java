package net.sevenstars.middleearth.mixin.local;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.SaveLoading;
import net.minecraft.test.TestServer;
import net.minecraft.world.dimension.DimensionOptions;
import net.minecraft.world.dimension.DimensionOptionsRegistryHolder;
import net.minecraft.world.gen.GeneratorOptions;
import net.minecraft.world.gen.WorldPreset;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.LinkedHashMap;
import java.util.Map;

// Applied only when a test run asks for it (see ProfileMixinPlugin): the game test server also gets the Middle-earth
// dimension (it otherwise ignores data pack dimensions), so worldgen tests can reach it; the flat test world stays
@Mixin(TestServer.class)
public class GenProfileTestServerMixin {
    @WrapOperation(method = "method_40377", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/gen/WorldPreset;createDimensionsRegistryHolder()Lnet/minecraft/world/dimension/DimensionOptionsRegistryHolder;"))
    private static DimensionOptionsRegistryHolder me$addMiddleEarth(WorldPreset preset, Operation<DimensionOptionsRegistryHolder> original,
                                                                    @Local(argsOnly = true) SaveLoading.LoadContextSupplierContext context) {
        DimensionOptionsRegistryHolder holder = original.call(preset);
        Map<net.minecraft.registry.RegistryKey<DimensionOptions>, DimensionOptions> dims = new LinkedHashMap<>(holder.dimensions());
        context.dimensionsRegistryManager().getOrThrow(RegistryKeys.DIMENSION).getOptionalValue(DimensionRegistryME.ME_DIMENSION_KEY)
                .ifPresent(options -> dims.put(DimensionRegistryME.ME_DIMENSION_KEY, options));
        return new DimensionOptionsRegistryHolder(dims);
    }

    // the test world has structures off
    @ModifyExpressionValue(method = "method_40377", at = @At(value = "FIELD", target = "Lnet/minecraft/test/TestServer;TEST_LEVEL:Lnet/minecraft/world/gen/GeneratorOptions;"))
    private static GeneratorOptions me$structuresOn(GeneratorOptions options) {
        return new GeneratorOptions(options.getSeed(), true, false);
    }
}
