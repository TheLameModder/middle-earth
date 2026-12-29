package net.sevenstars.middleearth.features.generation.ruins;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.fluid.FluidState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.tag.FluidTags;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.structure.StructureContext;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructurePieceType;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.StructureAccessor;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.special.ruintraps.RuinTrapBlocks;

// Where a Catacombs piece lies over a flooded piece of the Drowned Deep, a 3 x 3 of its floor is left rotten over a
// shaft that drops into the water below. Laid after both levels, in the chunk at the middle of their overlap, at the
// spot BreakthroughSpots picks: floor clear, level and dry, deep still water under it, only rock or air between, and
// no fluid round the shaft to pour in. Nothing changes when no spot passes
public final class HimringBreakthroughPiece extends StructurePiece {
    public static final StructurePieceType TYPE = (context, nbt) -> new HimringBreakthroughPiece(nbt);

    private final int split;    // the upper piece's lowest y: the floor is looked for at or above it

    public HimringBreakthroughPiece(BlockBox overlap, int split) {
        super(TYPE, 0, overlap);
        this.split = split;
    }

    private HimringBreakthroughPiece(NbtCompound nbt) {
        super(TYPE, nbt);
        this.split = nbt.getInt("split", boundingBox.getMinY());
    }

    public static void register() {
        Registry.register(Registries.STRUCTURE_PIECE, MiddleEarth.id("himring_breakthrough"), TYPE);
    }

    @Override
    protected void writeNbt(StructureContext context, NbtCompound nbt) {
        nbt.putInt("split", split);
    }

    @Override
    public void generate(StructureWorldAccess world, StructureAccessor structureAccessor, ChunkGenerator chunkGenerator, Random random, BlockBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
        BlockPos middle = boundingBox.getCenter();
        if (!chunkBox.contains(middle.getX(), chunkBox.getMinY(), middle.getZ())) return;
        // the shaft and the ring checked round it stay inside this chunk
        int x0 = Math.max(boundingBox.getMinX(), chunkBox.getMinX() + 1) + 1, x1 = Math.min(boundingBox.getMaxX(), chunkBox.getMaxX() - 1) - 1;
        int z0 = Math.max(boundingBox.getMinZ(), chunkBox.getMinZ() + 1) + 1, z1 = Math.min(boundingBox.getMaxZ(), chunkBox.getMaxZ() - 1) - 1;
        BlockPos.Mutable read = new BlockPos.Mutable();
        BreakthroughSpots.Spot spot = BreakthroughSpots.find((x, y, z) -> cell(world, read.set(x, y, z)),
                new BreakthroughSpots.Heights(boundingBox.getMinY(), split, boundingBox.getMaxY()), x0, x1, z0, z1);
        if (spot == null) return;
        BlockPos.Mutable at = new BlockPos.Mutable();
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                world.setBlockState(at.set(spot.x() + dx, spot.floor(), spot.z() + dz), RuinTrapBlocks.ROTTEN_FLOOR.getDefaultState(), 2);
                for (int y = spot.floor() - 1; y > spot.water(); y--) world.setBlockState(at.setY(y), Blocks.AIR.getDefaultState(), 2);
            }
        }
    }

    private static BreakthroughSpots.Cell cell(StructureWorldAccess world, BlockPos pos) {
        BlockState state = world.getBlockState(pos);
        FluidState fluid = state.getFluidState();
        if (fluid.isIn(FluidTags.WATER) && fluid.isStill()) return BreakthroughSpots.Cell.STILL_WATER;
        if (!fluid.isEmpty()) return BreakthroughSpots.Cell.OTHER_FLUID;
        if (state.isAir()) return BreakthroughSpots.Cell.AIR;
        if (!state.isFullCube(world, pos)) return BreakthroughSpots.Cell.OTHER;
        return state.hasBlockEntity() ? BreakthroughSpots.Cell.FULL_OTHER : BreakthroughSpots.Cell.ROCK;
    }
}
