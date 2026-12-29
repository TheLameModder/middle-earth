package net.sevenstars.middleearth.block.special.saplings;

import net.minecraft.block.BlockState;
import net.minecraft.block.SaplingBlock;
import net.minecraft.block.SaplingGenerator;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;

/**
 * A sapling of desert water that roots in sand as well as soil. World placement asks the sapling whether it would
 * survive, so the wild tree follows the same rule and stands on sandy banks too.
 */
public class SandSaplingBlock extends SaplingBlock {
    public SandSaplingBlock(SaplingGenerator generator, Settings settings) {
        super(generator, settings);
    }

    @Override
    protected boolean canPlantOnTop(BlockState floor, BlockView world, BlockPos pos) {
        return floor.isIn(BlockTags.SAND) || super.canPlantOnTop(floor, world, pos);
    }
}
