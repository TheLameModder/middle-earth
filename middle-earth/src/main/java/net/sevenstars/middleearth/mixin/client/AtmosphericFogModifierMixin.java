package net.sevenstars.middleearth.mixin.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.RenderTickCounter;
import net.minecraft.client.render.fog.AtmosphericFogModifier;
import net.minecraft.client.render.fog.FogData;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.math.ColorHelper;
import net.minecraft.util.math.MathHelper;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.biome.Biome;
import net.minecraft.block.enums.CameraSubmersionType;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerEntity;
import net.sevenstars.middleearth.client.clouds.Blizzard;
import net.sevenstars.middleearth.client.clouds.DustFog;
import net.sevenstars.middleearth.client.clouds.FogProfiles;
import net.sevenstars.middleearth.common.weather.WeatherFog;
import net.sevenstars.middleearth.client.settings.MeOptions;
import net.sevenstars.middleearth.common.weather.BiomeFogData;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.Optional;

@Environment(EnvType.CLIENT)
@Mixin(AtmosphericFogModifier.class)
public class AtmosphericFogModifierMixin {
    // change of the fog multipliers per tick, so the fog shifts gradually between two foggy biomes
    @Unique
    private static final float TRANSITION_SPEED = 0.004f;
    // change of the blend per tick, so the biome fog fades in and out of the vanilla fog
    @Unique
    private static final float BLEND_SPEED = 0.005f;
    @Unique
    private static float fogStartMultiplier = 1;
    @Unique
    private static float fogEndMultiplier = 1;
    // 0 is the vanilla fog only, 1 is the biome fog only
    @Unique
    private static float blend = 0;
    // change of the underground fog per tick, a couple of seconds from the surface to the dark
    @Unique
    private static final float UNDERGROUND_BLEND_SPEED = 0.02f;
    @Unique
    private static float undergroundBlend = 0;
    @Unique
    private static BiomeFogData.Underground undergroundFog = new BiomeFogData.Underground(50, 105);
    // which weather the fog last closed in to, for its colour
    @Unique
    private static boolean dustLead, dustHaboob;
    @Unique
    private static float dustWeight;

    @Inject(method = "applyStartEndModifier", at = @At("TAIL"))
    private void applyBiomeFog(FogData data, Camera camera, ClientWorld world, float viewDistance, RenderTickCounter tickCounter, CallbackInfo ci) {
        if(!DimensionRegistryME.isInMiddleEarth(world)) {
            blend = 0;
            undergroundBlend = 0;
            dustLead = false;
            return;
        }

        float deltaTicks = tickCounter.getDynamicDeltaTicks();
        Optional<RegistryKey<Biome>> biome = world.getBiome(camera.getBlockPos()).getKey();
        BiomeFogData.Underground cave = biome.map(FogProfiles::underground).orElse(null);
        // the last cave's fog stays while it fades out
        if(cave != null)
            undergroundFog = cave;
        undergroundBlend = approach(undergroundBlend, cave != null ? 1 : 0, deltaTicks * UNDERGROUND_BLEND_SPEED);
        if(undergroundBlend > 0) {
            float scale = MeOptions.fogDistance();
            float undergroundEnd = Math.min(undergroundFog.end() * scale, viewDistance);
            float vanillaEnd = Math.min(data.environmentalEnd, viewDistance);
            data.environmentalStart = MathHelper.lerp(undergroundBlend, Math.min(data.environmentalStart, vanillaEnd), Math.min(undergroundFog.start() * scale, undergroundEnd * 0.5f));
            data.environmentalEnd = MathHelper.lerp(undergroundBlend, vanillaEnd, undergroundEnd);
        }
        BiomeFogData.Fog biomeFog = biome.map(FogProfiles::surface).orElse(null);
        // rain/Snow thickens the fog
        float wetness = world.getRainGradient(tickCounter.getTickProgress(false));
        float targetStart = biomeFog == null ? 0 : MathHelper.lerp(wetness, biomeFog.clearStart(), biomeFog.start());
        float targetEnd = biomeFog == null ? 0 : MathHelper.lerp(wetness, biomeFog.clearEnd(), biomeFog.end());
        if(biomeFog == null) {
            blend = approach(blend, 0, deltaTicks * BLEND_SPEED);
        } else {
            if(blend <= 0) {
                fogStartMultiplier = targetStart;
                fogEndMultiplier = targetEnd;
            } else {
                fogStartMultiplier = approach(fogStartMultiplier, targetStart, deltaTicks * TRANSITION_SPEED);
                fogEndMultiplier = approach(fogEndMultiplier, targetEnd, deltaTicks * TRANSITION_SPEED);
            }
            blend = approach(blend, 1, deltaTicks * BLEND_SPEED);
        }
        if(blend > 0) {
            float start = data.environmentalStart, end = data.environmentalEnd;
            applyBiomeBlend(data, viewDistance);
            // the lava's heat keeps Orodruin's crater clear of the ash fog, thinning it with depth toward the lava
            net.minecraft.util.math.Vec3d eye = camera.getCameraPos();
            float clear = net.sevenstars.middleearth.client.clouds.AshFall.craterClear(eye.x, eye.y, eye.z);
            if(clear > 0) {
                data.environmentalStart = MathHelper.lerp(clear, data.environmentalStart, start);
                data.environmentalEnd = MathHelper.lerp(clear, data.environmentalEnd, end);
            }
        }
        weatherFog(data, camera);
    }

    // a blizzard closes the fog in to ~16-30 blocks at its worst, a sandstorm or haboob to 16-40, the gusts opening and
    // closing it; only the thicker of the two is used
    @Unique
    private static void weatherFog(FogData data, Camera camera) {
        float kb = WeatherFog.blizzardWeight(Blizzard.strength());
        float endB = WeatherFog.blizzardEnd(Blizzard.gust());
        float sand = DustFog.sandstorm(), haboob = DustFog.haboob();
        float kd = dustFogShown(camera) ? WeatherFog.dustWeight(sand, haboob) * (1 - undergroundBlend) : 0;
        float endD = WeatherFog.dustEnd(sand, haboob, DustFog.gust());
        dustLead = kd > 0 && WeatherFog.dustLeads(data.environmentalEnd, kd, endD, kb, endB);
        dustHaboob = haboob >= sand;
        dustWeight = kd;
        float k = dustLead ? kd : kb, target = dustLead ? endD : endB;
        if(k <= 0) return;
        data.environmentalStart = WeatherFog.start(data.environmentalStart, k);
        data.environmentalEnd = WeatherFog.end(data.environmentalEnd, k, target);
    }

    // submerged, blinded or in the Darkness the fog is theirs, not the dust's
    @Unique
    private static boolean dustFogShown(Camera camera) {
        if(camera.getSubmersionType() != CameraSubmersionType.NONE) return false;
        PlayerEntity player = MinecraftClient.getInstance().player;
        return player != null && !player.hasStatusEffect(StatusEffects.BLINDNESS) && !player.hasStatusEffect(StatusEffects.DARKNESS);
    }

    @Unique
    private static void applyBiomeBlend(FogData data, float viewDistance) {
        float renderDistanceFogLength = MathHelper.clamp(viewDistance / 10.0F, 4.0F, 64.0F);
        float scale = MeOptions.fogDistance();
        float biomeFogStart = (viewDistance - renderDistanceFogLength) * fogStartMultiplier * scale;
        float biomeFogEnd = viewDistance * fogEndMultiplier * scale;
        // rain may already bring the vanilla fog closer than the biome does
        if(biomeFogEnd >= data.environmentalEnd)
            return;
        // vanilla fog ends at 1024 blocks, past the view distance
        float vanillaFogEnd = Math.min(data.environmentalEnd, viewDistance);
        data.environmentalStart = MathHelper.lerp(blend, Math.min(data.environmentalStart, vanillaFogEnd), biomeFogStart);
        data.environmentalEnd = MathHelper.lerp(blend, vanillaFogEnd, biomeFogEnd);
    }

    // vanilla leans the fog colour towards the sky and sunrise by where the camera looks, meaningless underground:
    // there the colour is the biome's own, eased with the underground fog; the renderer's clear colour comes from here too
    @Inject(method = "getFogColor", at = @At("RETURN"), cancellable = true)
    private void undergroundFogColor(ClientWorld world, Camera camera, int viewDistance, float tickProgress, CallbackInfoReturnable<Integer> cir) {
        // a dust storm's fog goes the colour of its dust, as bright as the sky behind it
        if(dustLead && dustWeight > 0) {
            cir.setReturnValue(WeatherFog.dustColour(cir.getReturnValueI(), dustHaboob, dustWeight));
            return;
        }
        // a blizzard's fog goes flat grey-white, as bright as the sky behind it, so the night stays dark
        float b = Blizzard.strength();
        if(b > 0.01f && undergroundBlend <= 0) {
            int c = cir.getReturnValueI();
            float lum = (0.3f * ColorHelper.getRed(c) + 0.59f * ColorHelper.getGreen(c) + 0.11f * ColorHelper.getBlue(c)) / 255f;
            int v = Math.min(255, Math.round(lum * 1.12f * 255));
            int white = ColorHelper.getArgb(ColorHelper.getAlpha(c), Math.round(v * 0.97f), Math.round(v * 0.98f), v);
            cir.setReturnValue(ColorHelper.lerp(Math.min(1, b * 1.2f), c, white));
            return;
        }
        if(undergroundBlend <= 0) {
            // deep in Orodruin's crater what haze is left glows faintly with the lava
            net.minecraft.util.math.Vec3d eye = camera.getCameraPos();
            float clear = net.sevenstars.middleearth.client.clouds.AshFall.craterClear(eye.x, eye.y, eye.z);
            if(clear > 0) {
                int c = cir.getReturnValueI();
                cir.setReturnValue(ColorHelper.lerp(clear * 0.3f, c, ColorHelper.getArgb(ColorHelper.getAlpha(c), 120, 40, 14)));
            }
            return;
        }
        int biomeColor = camera.getEnvironmentAttributeInterpolator().get(EnvironmentAttributes.FOG_COLOR_VISUAL, tickProgress);
        cir.setReturnValue(ColorHelper.lerp(undergroundBlend, cir.getReturnValueI(), biomeColor));
    }

    @Unique
    private static float approach(float value, float target, float step) {
        if(value < target)
            return Math.min(value + step, target);
        return Math.max(value - step, target);
    }
}
