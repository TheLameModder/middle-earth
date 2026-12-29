package net.sevenstars.middleearth.mixin;

import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import net.sevenstars.middleearth.common.weather.Climate;
import net.sevenstars.middleearth.common.weather.WeatherOverrides;
import net.sevenstars.middleearth.common.weather.WeatherSetup;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// A Middle-earth biome's temperature is the climate's, on vanilla's scale (snow below 0.15 = 0°C), and is
// never cached: it changes with the hour and the fronts. Worldgen threads read the timeless mean
@Mixin(Biome.class)
public abstract class BiomeClimateMixin {
    // vanilla snows below this temperature (0°C on our scale) and freezes water there
    @Unique
    private static final float SNOW_BELOW = 0.15f;

    @Inject(method = "getTemperature(Lnet/minecraft/util/math/BlockPos;I)F", at = @At("HEAD"), cancellable = true)
    private void middleearth$climate(BlockPos pos, int seaLevel, CallbackInfoReturnable<Float> cir) {
        Biome biome = (Biome) (Object) this;
        if (!WeatherSetup.ME_BIOMES.contains(biome)) return;
        // what vanilla reads this for is snow: on a range with its own snow line, snow follows that line
        float bias = WeatherSetup.SNOW_CORRECTED.contains(biome) ? Climate.snowBias(pos.getX() + 0.5, pos.getZ() + 0.5) : 0;
        cir.setReturnValue(middleearth$value(pos, bias));
    }

    // water freezes by the plain air, never by a range's snow line
    @WrapOperation(method = "canSetIce(Lnet/minecraft/world/WorldView;Lnet/minecraft/util/math/BlockPos;Z)Z",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/biome/Biome;doesNotSnow(Lnet/minecraft/util/math/BlockPos;I)Z"), require = 1)
    private boolean middleearth$rawIce(Biome biome, BlockPos pos, int seaLevel, Operation<Boolean> original) {
        if (!WeatherSetup.SNOW_CORRECTED.contains(biome)) return original.call(biome, pos, seaLevel);
        return middleearth$value(pos, 0) >= SNOW_BELOW;
    }

    @Unique
    private static float middleearth$value(BlockPos pos, float bias) {
        String thread = Thread.currentThread().getName();
        boolean live = thread.equals("Server thread") || thread.equals("Render thread");
        float c = live ? Climate.air(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, Climate.clockTick(), Climate.clockTimeOfDay())
                : Climate.mean(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        float v = SNOW_BELOW + (c + bias) * 0.04f;
        if (live) {
            Climate.Precip p = WeatherOverrides.current().precip();
            if (p == Climate.Precip.SNOW || p == Climate.Precip.FREEZING_RAIN) v = Math.min(v, 0.1f);
            else if (p != null) v = Math.max(v, 0.2f);
        }
        return v;
    }

    // open sea never ices over; the frozen ocean keeps vanilla's rule
    @Inject(method = "canSetIce(Lnet/minecraft/world/WorldView;Lnet/minecraft/util/math/BlockPos;Z)Z", at = @At("HEAD"), cancellable = true)
    private void middleearth$openSea(net.minecraft.world.WorldView world, BlockPos pos, boolean doWaterCheck, CallbackInfoReturnable<Boolean> cir) {
        if (WeatherSetup.OPEN_SEA.contains((Biome) (Object) this)) cir.setReturnValue(false);
    }

    // the ash lands are dry: whatever the weather, no rain or snow reaches the ground there (ash falls instead)
    @Inject(method = "getPrecipitation(Lnet/minecraft/util/math/BlockPos;I)Lnet/minecraft/world/biome/Biome$Precipitation;", at = @At("HEAD"), cancellable = true)
    private void middleearth$ashLands(BlockPos pos, int seaLevel, CallbackInfoReturnable<Biome.Precipitation> cir) {
        if (WeatherSetup.ASH_BIOMES.contains((Biome) (Object) this)) cir.setReturnValue(Biome.Precipitation.NONE);
    }
}
