package net.sevenstars.middleearth.features.generation.ruins;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.entity.BrushableBlockEntity;
import net.minecraft.loot.LootTable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.WorldAccess;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.BlockRegistryME;
import net.sevenstars.middleearth.block.special.ruintraps.RuinTrapBlocks;

// The dig spots of the old sites: which buried form each floor block takes, and the brushing table a site's buried
// ground rolls (archaeology/<site>)
public final class RuinRemnants {
    private RuinRemnants() {
    }

    public static RegistryKey<LootTable> groundTable(String site) {
        return RegistryKey.of(RegistryKeys.LOOT_TABLE, MiddleEarth.id("archaeology/" + site));
    }

    // the buried form of a floor block, or null when it has none
    public static Block buried(BlockState floor) {
        if (floor.isOf(Blocks.GRAVEL)) return RuinTrapBlocks.BURIED_GRAVEL;
        if (floor.isOf(Blocks.SAND)) return RuinTrapBlocks.BURIED_SAND;
        if (floor.isOf(Blocks.DIRT) || floor.isOf(Blocks.COARSE_DIRT) || floor.isOf(Blocks.ROOTED_DIRT)) return RuinTrapBlocks.BURIED_DIRT;
        if (floor.isOf(Blocks.MUD)) return RuinTrapBlocks.BURIED_MUD;
        if (floor.isOf(BlockRegistryME.SILT)) return RuinTrapBlocks.BURIED_SILT;
        return null;
    }

    // puts a brushable block with its table at the position, written straight into the world
    public static void place(WorldAccess world, BlockPos pos, Block block, RegistryKey<LootTable> table, long seed) {
        world.setBlockState(pos, block.getDefaultState(), Block.NOTIFY_LISTENERS);
        if (world.getBlockEntity(pos) instanceof BrushableBlockEntity brushable) brushable.setLootTable(table, seed);
    }
}
