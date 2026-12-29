package net.sevenstars.middleearth.block.special.plants;

import net.minecraft.block.BlockState;
import net.minecraft.block.FlowerbedBlock;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.BlockView;
import net.minecraft.world.WorldView;

/**
 * A flat bed of small mushrooms. Most only take hold in the dark, as vanilla mushrooms do; the open-ground kinds also
 * grow on dirt in full sun, by the same rule as {@link OpenGroundMushroomBlock}.
 */
public class FlowerbedMushroomBlock extends FlowerbedBlock {
    public enum LightRule { DARK, OPEN_GROUND }

    private final LightRule rule;

    public FlowerbedMushroomBlock(Settings settings) {
        this(settings, LightRule.DARK);
    }

    public FlowerbedMushroomBlock(Settings settings, LightRule rule) {
        super(settings);
        this.rule = rule;
    }

    @Override
    public boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
        if (rule == LightRule.OPEN_GROUND) return OpenGroundMushroomBlock.canGrowAt(world, pos);
        BlockPos blockPos = pos.down();
        BlockState blockState = world.getBlockState(blockPos);
        if (blockState.isIn(BlockTags.MUSHROOM_GROW_BLOCK)) {
            return true;
        }
        return world.getBaseLightLevel(pos, 0) < OpenGroundMushroomBlock.DARK_LIGHT && this.canPlantOnTop(blockState, world, blockPos);
    }

    @Override
    protected boolean canPlantOnTop(BlockState floor, BlockView world, BlockPos pos) {
        return floor.isOpaqueFullCube();
    }
}
