package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.world.gen.feature.GeodeFeature;
import net.minecraft.world.gen.feature.GeodeFeatureConfig;
import net.minecraft.world.gen.feature.util.FeatureContext;
import net.sevenstars.middleearth.perf.ReusedIterators;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.Iterator;
import java.util.List;

/** The geode walks its point and crack lists for every block of its box; those walks reuse their iterators. */
@Mixin(GeodeFeature.class)
public abstract class GeodeLoopMixin {
    @WrapMethod(method = "generate", require = 1)
    private boolean middleearth$iteratorScope(FeatureContext<GeodeFeatureConfig> context, Operation<Boolean> original) {
        int scope = ReusedIterators.open();
        try {
            return original.call(context);
        } finally {
            ReusedIterators.close(scope);
        }
    }

    @WrapOperation(method = "generate", at = @At(value = "INVOKE", target = "Ljava/util/List;iterator()Ljava/util/Iterator;"), require = 3, allow = 3)
    private Iterator<?> middleearth$reusedIterator(List<?> list, Operation<Iterator<?>> original) {
        return ReusedIterators.over(list);
    }
}
