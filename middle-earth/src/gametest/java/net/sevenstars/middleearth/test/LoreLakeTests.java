package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.gen.GenerationStep;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.sevenstars.middleearth.common.weather.WeatherSetup;
import net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME;
import net.sevenstars.middleearth.features.generation.biomes.BiomeTagsME;
import net.sevenstars.middleearth.features.generation.biomes.surface.LoreLakes;
import net.sevenstars.middleearth.features.water.ice.RiverIce;

import java.util.List;
import java.util.Set;

/**
 * Mirrormere's own lake biome: it replaces the pond only inside its box and nowhere else, nothing grows on or over its
 * water, it never ices at worldgen, and its live ice stays within RiverIce.EDGE_ICE of the bank in any cold.
 */
public class LoreLakeTests {
    // Mirrormere's painted pond in the map cache of 21 December (measured): one connected patch of 2,358 pixels
    private static final int POND_MIN_X = 97568, POND_MAX_X = 97763, POND_MIN_Z = 72832, POND_MAX_Z = 73111;
    // the cave lichen, deep underground, is the only vegetation every biome carries
    private static final Set<String> ALLOWED_VEGETATION = Set.of("minecraft:glow_lichen");
    private static final float COLDEST = -40, WARMEST = 5, STEP = 0.5f;
    private static final int MAX_BANK = 64, MAX_WIDTH = 128;

    private static LoreLakes.Lake mirrormere(TestContext ctx) {
        List<LoreLakes.Lake> lakes = LoreLakes.lakes();
        ctx.assertTrue(lakes.size() == 1, "expected only Mirrormere in lore_lakes.json, found " + lakes.size());
        LoreLakes.Lake lake = lakes.getFirst();
        ctx.assertTrue(lake.biome().equals(BiomeKeyRegistryME.MIRRORMERE_LAKE) && lake.from().equals(BiomeKeyRegistryME.POND),
                "Mirrormere's entry should turn pond into mirrormere_lake");
        return lake;
    }

    @GameTest
    public void replacesPondOnlyInItsBox(TestContext ctx) {
        LoreLakes.Lake lake = mirrormere(ctx);
        ctx.assertTrue(lake.holds(POND_MIN_X, POND_MIN_Z) && lake.holds(POND_MAX_X, POND_MAX_Z),
                "the box does not hold Mirrormere's painted pond");
        int cx = (POND_MIN_X + POND_MAX_X) / 2, cz = (POND_MIN_Z + POND_MAX_Z) / 2;
        ctx.assertTrue(LoreLakes.surface(BiomeKeyRegistryME.POND, cx, cz).equals(BiomeKeyRegistryME.MIRRORMERE_LAKE), "the middle of the lake kept the pond");
        int[][] outside = {{lake.minX() - 1, cz}, {lake.maxX() + 1, cz}, {cx, lake.minZ() - 1}, {cx, lake.maxZ() + 1}, {0, 0}};
        for (int[] p : outside) {
            ctx.assertTrue(LoreLakes.surface(BiomeKeyRegistryME.POND, p[0], p[1]).equals(BiomeKeyRegistryME.POND),
                    "a pond outside Mirrormere's box changed at " + p[0] + " " + p[1]);
        }
        for (RegistryKey<Biome> other : List.of(BiomeKeyRegistryME.RIVER, BiomeKeyRegistryME.MISTY_MOUNTAINS_BASE, BiomeKeyRegistryME.FROZEN_POND)) {
            ctx.assertTrue(LoreLakes.surface(other, cx, cz).equals(other), other.getValue() + " changed inside Mirrormere's box");
        }
        ctx.complete();
    }

    @GameTest
    public void nothingGrowsOnTheWater(TestContext ctx) {
        Registry<Biome> biomes = ctx.getWorld().getRegistryManager().getOrThrow(RegistryKeys.BIOME);
        RegistryEntry<Biome> lake = biomes.getOrThrow(BiomeKeyRegistryME.MIRRORMERE_LAKE);
        List<RegistryEntryList<PlacedFeature>> steps = lake.value().getGenerationSettings().getFeatures();
        int vegetal = GenerationStep.Feature.VEGETAL_DECORATION.ordinal();
        if (vegetal < steps.size()) {
            for (RegistryEntry<PlacedFeature> f : steps.get(vegetal)) {
                String id = f.getKey().map(k -> k.getValue().toString()).orElse("inline");
                ctx.assertTrue(ALLOWED_VEGETATION.contains(id), "Mirrormere grows " + id);
            }
        }
        ctx.assertTrue(lake.isIn(BiomeTagsME.EDGE_ICE_ONLY), "Mirrormere is not tagged edge_ice_only");
        ctx.assertTrue(WeatherSetup.EDGE_ICE.contains(lake.value()), "the weather never picked up Mirrormere's edge-ice tag");
        ctx.assertTrue(!WeatherSetup.EDGE_ICE.contains(biomes.getValueOrThrow(BiomeKeyRegistryME.POND)), "plain ponds became edge-ice-only");
        ctx.assertTrue(!lake.value().canSetIce(ctx.getWorld(), ctx.getAbsolutePos(BlockPos.ORIGIN), false),
                "worldgen's frozen top layer may still ice Mirrormere over");
        ctx.complete();
    }

    @GameTest
    public void middleStaysOpenInAnyCold(TestContext ctx) {
        for (RiverIce.Water w : RiverIce.Water.values()) {
            for (float t = COLDEST; t <= WARMEST; t += STEP) {
                for (int bank = 1; bank <= MAX_BANK; bank++) {
                    RiverIce.Stage s = RiverIce.edgeOnly(RiverIce.target(w, t, bank, MAX_WIDTH, 0, 0), bank);
                    if (bank > RiverIce.EDGE_ICE) {
                        ctx.assertTrue(s == RiverIce.Stage.OPEN, w + " at " + t + " °C holds " + s + " " + bank + " blocks from the bank");
                    }
                }
            }
        }
        RiverIce.Stage edge = RiverIce.edgeOnly(RiverIce.target(RiverIce.Water.POND, COLDEST, 1, MAX_WIDTH, 0, 0), 1);
        ctx.assertTrue(edge == RiverIce.Stage.ICE, "the bank itself no longer ices in hard frost");
        ctx.complete();
    }
}
