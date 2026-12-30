package net.sevenstars.middleearth.features.smithing.heat.datagen;

import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.particle.ParticleEffect;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.sound.SoundEvent;
import net.minecraft.sound.SoundEvents;
import net.minecraft.state.property.Properties;

import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.features.smithing.heat.HeatSource;
import net.sevenstars.middleearth.registries.DynamicRegistriesME;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Datagen: the fires a piece can be heated in, each with the most heat it gives, how long it takes to get there, and
 * the particle and sound it shows while heating. A fire that can go out heats only while lit.
 */
public final class HeatSourceContent {
    private static final Map<String, String> LIT = Map.of(Properties.LIT.getName(), "true");
    private static final Map<String, String> ALWAYS = Map.of();
    // a piece left lying near the fire loses heat at the default rate
    private static final float SET_DOWN_FACTOR = 2.5F;

    private HeatSourceContent() {
    }

    public static void bootstrap(Registerable<HeatSource> context) {
        fire(context, "big_brazier", List.of(DecorativeBlockRegistryME.BIG_BRAZIER,
            DecorativeBlockRegistryME.GILDED_BIG_BRAZIER), LIT, 70, 8F, ParticleTypes.FLAME,
            SoundEvents.BLOCK_FIRE_AMBIENT);
        fire(context, "bonfire", List.of(DecorativeBlockRegistryME.BONFIRE), LIT, 60, 10F, ParticleTypes.FLAME,
            SoundEvents.BLOCK_FIRE_AMBIENT);
        fire(context, "campfire", List.of(Blocks.CAMPFIRE), LIT, 50, 10F, ParticleTypes.FLAME,
            SoundEvents.BLOCK_FIRE_AMBIENT);
        fire(context, "fire_bowl", List.of(DecorativeBlockRegistryME.FIRE_BOWL), LIT, 60, 8F, ParticleTypes.FLAME,
            SoundEvents.BLOCK_FIRE_AMBIENT);
        fire(context, "lava", List.of(Blocks.LAVA), ALWAYS, 140, 1.1667F, ParticleTypes.LAVA,
            SoundEvents.BLOCK_LAVA_POP);
        fire(context, "magma_block", List.of(Blocks.MAGMA_BLOCK), ALWAYS, 60, 10F, ParticleTypes.SMOKE,
            SoundEvents.BLOCK_LAVA_AMBIENT);
        fire(context, "small_brazier", List.of(DecorativeBlockRegistryME.SMALL_BRAZIER,
            DecorativeBlockRegistryME.GILDED_SMALL_BRAZIER), LIT, 60, 8F, ParticleTypes.FLAME,
            SoundEvents.BLOCK_FIRE_AMBIENT);
        fire(context, "soul_campfire", List.of(Blocks.SOUL_CAMPFIRE), LIT, 70, 10F, ParticleTypes.SOUL_FIRE_FLAME,
            SoundEvents.BLOCK_FIRE_AMBIENT);
    }

    private static void fire(Registerable<HeatSource> context, String name, List<Block> blocks,
                             Map<String, String> properties, int maxHeat, float secondsToMax, ParticleEffect particle,
                             SoundEvent sound) {
        HeatSource source = new HeatSource(blocks, List.of(), properties, maxHeat, secondsToMax, SET_DOWN_FACTOR,
            Optional.of(particle), Optional.of(sound.id()));
        context.register(RegistryKey.of(DynamicRegistriesME.HEAT_SOURCE, MiddleEarth.id(name)), source);
    }
}
