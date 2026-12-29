package net.sevenstars.middleearth.features.generation.ruins;

import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.structure.StructureContext;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructurePieceType;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.StructureAccessor;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.generation.chunkgen.ShapedGround;

// The ground under the Himring fortress. The terrain itself raises the hill (shapeGround) to the mound the structure's
// JSON sets: the inner court level on the crown, the outer courtyard a terrace lower, and outside the outer wall a
// smooth fall back to the island's own ground. Before the jigsaw pieces are laid on it, this piece clears the air over
// the courts and fills any gap under them with stone footing; the paving, walls and buildings come from the templates
public final class HimringFortressPiece extends StructurePiece implements ShapedGround {
    public static final StructurePieceType TYPE = (context, nbt) -> new HimringFortressPiece(nbt);
    private static final BlockState AIR = Blocks.AIR.getDefaultState();

    private final BlockPos center;
    private final int floor;
    private final BlockRotation rotation;
    private final float run;
    private final MoundGround ground;

    public HimringFortressPiece(BlockPos center, int floor, BlockRotation rotation, float run, MoundGround ground) {
        super(TYPE, 0, box(center, floor, ground));
        this.center = center;
        this.floor = floor;
        this.rotation = rotation;
        this.run = run;
        this.ground = ground;
    }

    private HimringFortressPiece(NbtCompound nbt) {
        super(TYPE, nbt);
        this.center = BlockPos.fromLong(nbt.getLong("center", 0L));
        this.floor = nbt.getInt("floor", center.getY());
        this.rotation = BlockRotation.values()[Math.floorMod(nbt.getInt("rotation", 0), BlockRotation.values().length)];
        this.ground = nbt.get("ground", MoundGround.CODEC).orElse(MoundGround.HIMRING);
        this.run = nbt.getFloat("run", ground.runMin());
    }

    private static BlockBox box(BlockPos center, int floor, MoundGround ground) {
        int reach = ground.reach();
        return new BlockBox(center.getX() - reach, floor - ground.fillDepth(), center.getZ() - reach, center.getX() + reach, floor + ground.clearAbove(), center.getZ() + reach);
    }

    public static void register() {
        Registry.register(Registries.STRUCTURE_PIECE, MiddleEarth.id("himring_fortress"), TYPE);
    }

    @Override
    protected void writeNbt(StructureContext context, NbtCompound nbt) {
        nbt.putLong("center", center.asLong());
        nbt.putInt("floor", floor);
        nbt.putInt("rotation", rotation.ordinal());
        nbt.putFloat("run", run);
        nbt.put("ground", MoundGround.CODEC, ground);
    }

    @Override
    public float shapeGround(int x, int z, float height) {
        return ground.shape(center, floor, run, x, z, height);
    }

    @Override
    public void generate(StructureWorldAccess world, StructureAccessor structureAccessor, ChunkGenerator chunkGenerator, Random random, BlockBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
        BlockState footing = Registries.BLOCK.get(ground.footing()).getDefaultState();
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int x = chunkBox.getMinX(); x <= chunkBox.getMaxX(); x++) {
            for (int z = chunkBox.getMinZ(); z <= chunkBox.getMaxZ(); z++) {
                int dx = x - center.getX(), dz = z - center.getZ();
                if (!ground.inWalls(dx, dz)) continue;
                int level = ground.inCourt(dx, dz) ? floor : floor - ground.terraceDrop();
                int top = RuinKit.terrainTop(x, z);
                for (int y = level; y <= Math.max(top, floor + ground.clearAbove()); y++) set(world, chunkBox, pos.set(x, y, z), AIR);
                for (int y = Math.max(top + 1, level - ground.fillDepth()); y < level - 1; y++) set(world, chunkBox, pos.set(x, y, z), footing);
            }
        }
    }

    private static void set(StructureWorldAccess world, BlockBox chunkBox, BlockPos pos, BlockState state) {
        if (chunkBox.contains(pos)) world.setBlockState(pos, state, 2);
    }
}
