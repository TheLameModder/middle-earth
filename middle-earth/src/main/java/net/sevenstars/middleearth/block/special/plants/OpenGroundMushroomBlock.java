package net.sevenstars.middleearth.block.special.plants;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.PlantBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.world.BlockView;
import net.minecraft.world.WorldView;

/**
 * A mushroom that grows out in the open as well as in the dark: on mycelium or podzol, on any dirt or grass in full sun,
 * or on any solid ground where the light is low, as a vanilla mushroom would. It slowly spreads to nearby ground it could
 * be placed on, never past a few in one patch.
 */
public class OpenGroundMushroomBlock extends PlantBlock {
    public static final MapCodec<OpenGroundMushroomBlock> CODEC = createCodec(OpenGroundMushroomBlock::new);
    private static final VoxelShape SHAPE = Block.createCuboidShape(5.0, 0.0, 5.0, 11.0, 6.0, 11.0);

    /** Brighter than this, a mushroom off dirt or mycelium can't take hold (as vanilla). */
    public static final int DARK_LIGHT = 13;
    /** One random tick in this many tries to spread. */
    private static final int SPREAD_CHANCE = 25;
    /** No spreading once this many stand within {@link #PATCH_RADIUS} across and one block up or down. */
    public static final int PATCH_CAP = 5;
    public static final int PATCH_RADIUS = 4;

    public OpenGroundMushroomBlock(Settings settings) {
        super(settings);
    }

    @Override
    protected MapCodec<? extends PlantBlock> getCodec() {
        return CODEC;
    }

    @Override
    protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
        return SHAPE;
    }

    @Override
    protected boolean canPlaceAt(BlockState state, WorldView world, BlockPos pos) {
        return canGrowAt(world, pos);
    }

    /** Where a sun-tolerant mushroom can stand; shared with the white mushroom tiller. */
    public static boolean canGrowAt(WorldView world, BlockPos pos) {
        BlockPos below = pos.down();
        BlockState floor = world.getBlockState(below);
        if (floor.isIn(BlockTags.MUSHROOM_GROW_BLOCK)) return true;
        if (floor.isIn(BlockTags.DIRT) && floor.isSideSolidFullSquare(world, below, Direction.UP)) return true;
        return world.getBaseLightLevel(pos, 0) < DARK_LIGHT && floor.isOpaqueFullCube();
    }

    @Override
    protected void randomTick(BlockState state, ServerWorld world, BlockPos pos, Random random) {
        if (random.nextInt(SPREAD_CHANCE) != 0 || patchIsFull(world, pos)) return;
        BlockPos to = pos.add(random.nextInt(3) - 1, random.nextInt(2) - random.nextInt(2), random.nextInt(3) - 1);
        if (world.isAir(to) && state.canPlaceAt(world, to)) {
            world.setBlockState(to, state, Block.NOTIFY_LISTENERS);
        }
    }

    private boolean patchIsFull(ServerWorld world, BlockPos pos) {
        int left = PATCH_CAP;
        for (BlockPos p : BlockPos.iterate(pos.add(-PATCH_RADIUS, -1, -PATCH_RADIUS), pos.add(PATCH_RADIUS, 1, PATCH_RADIUS))) {
            if (world.getBlockState(p).isOf(this) && --left <= 0) return true;
        }
        return false;
    }
}
