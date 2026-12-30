package net.sevenstars.middleearth.datageneration.content;

import net.minecraft.block.Block;
import net.sevenstars.middleearth.features.cooking.CookingBlocks;
import net.sevenstars.middleearth.features.cooking.barley.BarleyBlocks;
import net.sevenstars.middleearth.features.cooking.caraway.CarawayBlocks;
import net.sevenstars.middleearth.features.cooking.herb.HerbBlocks;
import net.sevenstars.middleearth.features.cooking.lembas.LembasBlocks;
import net.sevenstars.middleearth.features.farming.FarmingBlocks;

import java.util.ArrayList;
import java.util.List;

/**
 * The crop blocks that get no name from an item: each is planted from a separate seed or root, so nothing else writes
 * the block's own name, which shows in block tooltips. The language provider names each after its block id. Crops
 * named elsewhere (oats, millet and cardamom) are left out, as a second name for one key fails the run.
 */
public final class CropNames {
    public static final List<Block> CROPS = crops();

    private CropNames() {
    }

    private static List<Block> crops() {
        List<Block> crops = new ArrayList<>(List.of(CookingBlocks.GINGER_CROP, BarleyBlocks.BARLEY_CROP,
            CarawayBlocks.CARAWAY_CROP, LembasBlocks.LEMBAS_GRAIN_CROP, FarmingBlocks.TOMATO_CROP,
            FarmingBlocks.BELL_PEPPER_CROP, FarmingBlocks.CUCUMBER_CROP, FarmingBlocks.FLAX_CROP,
            FarmingBlocks.GARLIC_CROP, FarmingBlocks.LEEK_CROP, FarmingBlocks.LETTUCE_CROP, FarmingBlocks.ONION_CROP,
            FarmingBlocks.PIPEWEED_CROP));
        crops.addAll(HerbBlocks.CROPS.values());
        return List.copyOf(crops);
    }
}
