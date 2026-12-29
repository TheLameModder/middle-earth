package net.sevenstars.middleearth.test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.FenceBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.FluidBlock;
import net.minecraft.block.ScaffoldingBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.SnowBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.enums.BlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.WorldChunk;
import net.sevenstars.middleearth.perf.collision.BlockShapeCache;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Kept block shapes give exactly vanilla's block collisions: over thousands of random moves through mixed terrain the
 * kept list holds the same shapes in the same order as vanilla's walk, and the movement worked out from each is the same
 * to the last bit. A placed block, a replaced section or another world means the blocks are read afresh, and blocks
 * whose shape depends on the entity (scaffolding, powder snow, water) always take vanilla's walk.
 */
public class BlockShapeCacheTests {
    private static final Logger LOG = LoggerFactory.getLogger("middle-earth-test");
    private static final int MOVES = 10_000;
    // the terrain fills x and z 1..6 of the test area, two layers high above a stone floor
    private static final int LOW = 1, HIGH = 6, FLOOR_Y = 1, TOP_Y = 3;
    // one random block changes every this many moves, so kept shapes must notice writes as they go
    private static final int CHANGE_EVERY = 40;
    // a random move is up to MAX_MOVE along each axis, though most are a walking mob's WALK; each is held for HOLD moves
    // (a mob keeps its heading), and one in JUMP_ODDS moves jumps somewhere new instead of walking on
    private static final double MAX_MOVE = 1.2, WALK = 0.15;
    private static final int HOLD = 4, BIG_MOVE_ODDS = 5, JUMP_ODDS = 25;
    private static final double COW_WIDTH = 0.9, COW_HEIGHT = 1.4;

    @GameTest(maxTicks = 40)
    public void keptShapesMatchVanillaOverMixedTerrain(TestContext context) {
        Random random = new Random(20261225L);
        floor(context);
        for (int x = LOW; x <= HIGH; x++)
            for (int z = LOW; z <= HIGH; z++)
                for (int y = FLOOR_Y + 1; y <= TOP_Y; y++)
                    context.setBlockState(new BlockPos(x, y, z), randomBlock(random));
        MobEntity cow = cow(context);
        ServerWorld world = context.getWorld();
        BlockShapeCache.Slots slots = new BlockShapeCache.Slots();
        Vec3d at = context.getAbsolute(new Vec3d(3.5, FLOOR_Y + 1, 3.5));
        int kept = 0;
        Vec3d movement = Vec3d.ZERO;
        for (int move = 0; move < MOVES; move++) {
            if (move % CHANGE_EVERY == 0) context.setBlockState(randomPos(random), randomBlock(random));
            if (random.nextInt(JUMP_ODDS) == 0) at = context.getAbsolute(new Vec3d(randomIn(random), FLOOR_Y + 1 + random.nextDouble() * 2, randomIn(random)));
            Box box = cowBox(at);
            if (move % HOLD == 0) movement = randomHeading(random);
            Box swept = box.stretch(movement);
            List<VoxelShape> vanilla = new ArrayList<>();
            world.getBlockCollisions(cow, swept).forEach(vanilla::add);
            Iterable<VoxelShape> shapes = BlockShapeCache.kept(world, slots, swept);
            if (shapes != null) {
                kept++;
                List<VoxelShape> keptShapes = new ArrayList<>();
                shapes.forEach(keptShapes::add);
                context.assertTrue(BlockShapeCache.sameShapes(keptShapes, vanilla), "move " + move + ": kept shapes " + keptShapes
                        + " differ from vanilla's " + vanilla);
                Vec3d expected = offset(movement, box, vanilla), actual = offset(movement, box, keptShapes);
                context.assertTrue(sameBits(expected, actual), "move " + move + ": movement " + actual + " differs from vanilla's " + expected);
            }
            at = clamp(context, at.add(movement.multiply(1.0 / HOLD)));
        }
        context.assertTrue(kept > MOVES / 4, "only " + kept + " of " + MOVES + " moves used kept shapes, so the test proves little");
        context.assertTrue(slots.rebuilds() < kept, "kept shapes were read afresh on almost every move (" + slots.rebuilds() + " times)");
        context.complete();
    }

    @GameTest
    public void aPlacedBlockIsSeenAtOnce(TestContext context) {
        floor(context);
        ServerWorld world = context.getWorld();
        BlockShapeCache.Slots slots = new BlockShapeCache.Slots();
        Box swept = cowBox(context.getAbsolute(new Vec3d(3.5, FLOOR_Y + 1, 3.5))).stretch(1, 0, 0);
        int before = count(BlockShapeCache.kept(world, slots, swept));
        context.assertTrue(count(BlockShapeCache.kept(world, slots, swept)) == before && slots.rebuilds() == 1,
                "the same box was read afresh with nothing changed");
        context.setBlockState(new BlockPos(4, FLOOR_Y + 1, 3), Blocks.STONE.getDefaultState());
        List<VoxelShape> vanilla = new ArrayList<>();
        world.getBlockCollisions(null, swept).forEach(vanilla::add);
        Iterable<VoxelShape> after = BlockShapeCache.kept(world, slots, swept);
        context.assertTrue(slots.rebuilds() == 2, "the placed block didn't make the shapes be read afresh");
        context.assertTrue(count(after) == before + 1 && BlockShapeCache.sameShapes(after, vanilla), "the placed block is missing from the kept shapes");
        context.complete();
    }

    @GameTest
    public void entityDependentShapesTakeVanillasWalk(TestContext context) {
        floor(context);
        ServerWorld world = context.getWorld();
        BlockState[] dependent = {Blocks.SCAFFOLDING.getDefaultState(), Blocks.POWDER_SNOW.getDefaultState(), Blocks.WATER.getDefaultState()};
        Box swept = cowBox(context.getAbsolute(new Vec3d(3.5, FLOOR_Y + 1, 3.5)));
        for (BlockState state : dependent) {
            context.setBlockState(new BlockPos(3, FLOOR_Y + 1, 3), state);
            context.assertTrue(BlockShapeCache.kept(world, new BlockShapeCache.Slots(), swept) == null,
                    state.getBlock() + " beside the entity was kept, though its shape depends on the entity");
        }
        context.complete();
    }

    @GameTest
    public void aReplacedSectionIsReadAfresh(TestContext context) {
        floor(context);
        ServerWorld world = context.getWorld();
        BlockPos inside = context.getAbsolutePos(new BlockPos(3, FLOOR_Y + 1, 3));
        BlockShapeCache.Slots slots = new BlockShapeCache.Slots();
        Box swept = cowBox(Vec3d.ofBottomCenter(inside));
        BlockShapeCache.kept(world, slots, swept);
        WorldChunk chunk = world.getWorldChunk(inside);
        ChunkSection[] sections = chunk.getSectionArray();
        int index = chunk.getSectionIndex(inside.getY());
        ChunkSection original = sections[index];
        // the same blocks in a new section object, as a chunk read back from disk would have
        sections[index] = original.copy();
        try {
            BlockShapeCache.kept(world, slots, swept);
            context.assertTrue(slots.rebuilds() == 2, "a replaced section with the same blocks was trusted");
        } finally {
            sections[index] = original;
        }
        context.complete();
    }

    @GameTest
    public void anotherWorldIsReadAfresh(TestContext context) {
        floor(context);
        ServerWorld world = context.getWorld();
        ServerWorld other = world.getServer().getWorld(World.NETHER);
        context.assertTrue(other != null && other != world, "no second world to move into");
        BlockShapeCache.Slots slots = new BlockShapeCache.Slots();
        Box swept = cowBox(context.getAbsolute(new Vec3d(3.5, FLOOR_Y + 1, 3.5)));
        BlockShapeCache.kept(world, slots, swept);
        BlockShapeCache.kept(other, slots, swept);
        context.assertTrue(slots.rebuilds() == 2, "shapes kept in one world were used in another");
        context.complete();
    }

    // blocks are judged by whose shape rules they use; a block keeping the default collision rule but drawing its outline
    // from a neighbour is never kept. Such a block can't be placed here (the block registry is closed while tests run),
    // so its class is judged without making one
    @GameTest
    public void blocksAreJudgedByTheirShapeRules(TestContext context) {
        for (String name : new String[] {BlockShapeCache.COLLISION_SHAPE, BlockShapeCache.OUTLINE_SHAPE}) {
            try {
                AbstractBlock.class.getDeclaredMethod(name, BlockState.class, BlockView.class, BlockPos.class, ShapeContext.class);
            } catch (NoSuchMethodException e) {
                context.assertTrue(false, "AbstractBlock has no shape method " + name + ", so no block would ever be kept");
            }
        }
        context.assertTrue(BlockShapeCache.keepableClass(Block.class), "a plain block isn't kept");
        context.assertTrue(BlockShapeCache.keepableClass(PlainStairs.class), "a stairs block of another mod with no rules of its own isn't kept");
        context.assertTrue(BlockShapeCache.keepableClass(FenceBlock.class), "a fence isn't kept");
        context.assertFalse(BlockShapeCache.keepableClass(NeighbourOutlineBlock.class), "a block whose outline reads its neighbour is kept");
        context.assertFalse(BlockShapeCache.keepableClass(ShulkerBoxBlock.class), "a shulker box is kept");
        context.assertFalse(BlockShapeCache.keepableClass(ScaffoldingBlock.class), "scaffolding is kept");
        context.assertFalse(BlockShapeCache.keepableClass(FluidBlock.class), "a fluid is kept");
        context.complete();
    }

    // judged by class only, never made: keeps the default collision rule, draws its outline from the block above
    private static final class NeighbourOutlineBlock extends Block {
        private NeighbourOutlineBlock(Settings settings) {
            super(settings);
        }

        @Override
        protected VoxelShape getOutlineShape(BlockState state, BlockView world, BlockPos pos, ShapeContext context) {
            return world.getBlockState(pos.up()).isAir() ? VoxelShapes.fullCube() : VoxelShapes.empty();
        }
    }

    // judged by class only, never made: another mod's stairs with no shape rules of its own
    private static final class PlainStairs extends StairsBlock {
        private PlainStairs(BlockState base, Settings settings) {
            super(base, settings);
        }
    }

    /** With the cache switched on, a real entity's moves through it end exactly where vanilla's would. */
    @GameTest
    public void movingThroughTheCacheMatchesVanilla(TestContext context) {
        if (!BlockShapeCache.ENABLED) {
            LOG.info("The block shape cache is off (turn it on with -Dmiddleearth.blockShapeCache=true); moving through it not checked");
            context.complete();
            return;
        }
        Random random = new Random(7L);
        floor(context);
        for (int x = LOW; x <= HIGH; x++)
            for (int z = LOW; z <= HIGH; z++)
                context.setBlockState(new BlockPos(x, FLOOR_Y + 1, z), randomBlock(random));
        MobEntity cow = cow(context);
        ServerWorld world = context.getWorld();
        for (int move = 0; move < MOVES / 10; move++) {
            Box box = cowBox(context.getAbsolute(new Vec3d(randomIn(random), FLOOR_Y + 1 + random.nextDouble(), randomIn(random))));
            Vec3d movement = new Vec3d(randomMove(random), randomMove(random), randomMove(random));
            Vec3d moved = Entity.adjustMovementForCollisions(cow, movement, box, world, List.of());
            List<VoxelShape> vanilla = new ArrayList<>();
            world.getBlockCollisions(cow, box.stretch(movement)).forEach(vanilla::add);
            Vec3d expected = offset(movement, box, vanilla);
            context.assertTrue(sameBits(expected, moved), "move " + move + ": the entity moved " + moved + ", vanilla " + expected);
        }
        context.complete();
    }

    // vanilla's sweep, axis by axis: Y first, then the larger of X and Z
    private static Vec3d offset(Vec3d movement, Box box, List<VoxelShape> shapes) {
        if (shapes.isEmpty()) return movement;
        double y = movement.y == 0 ? 0 : VoxelShapes.calculateMaxOffset(Direction.Axis.Y, box, shapes, movement.y);
        Box moved = box.offset(0, y, 0);
        boolean zFirst = Math.abs(movement.x) < Math.abs(movement.z);
        double first = 0, second = 0;
        Direction.Axis a = zFirst ? Direction.Axis.Z : Direction.Axis.X, b = zFirst ? Direction.Axis.X : Direction.Axis.Z;
        double along = zFirst ? movement.z : movement.x, across = zFirst ? movement.x : movement.z;
        if (along != 0) first = VoxelShapes.calculateMaxOffset(a, moved, shapes, along);
        moved = zFirst ? moved.offset(0, 0, first) : moved.offset(first, 0, 0);
        if (across != 0) second = VoxelShapes.calculateMaxOffset(b, moved, shapes, across);
        return zFirst ? new Vec3d(second, y, first) : new Vec3d(first, y, second);
    }

    private static boolean sameBits(Vec3d a, Vec3d b) {
        return Double.doubleToRawLongBits(a.x) == Double.doubleToRawLongBits(b.x)
                && Double.doubleToRawLongBits(a.y) == Double.doubleToRawLongBits(b.y)
                && Double.doubleToRawLongBits(a.z) == Double.doubleToRawLongBits(b.z);
    }

    private static BlockState randomBlock(Random random) {
        Direction facing = Direction.fromHorizontalQuarterTurns(random.nextInt(4));
        return switch (random.nextInt(11)) {
            case 0 -> Blocks.STONE.getDefaultState();
            case 1 -> Blocks.OAK_STAIRS.getDefaultState().with(StairsBlock.FACING, facing)
                    .with(StairsBlock.HALF, random.nextBoolean() ? BlockHalf.TOP : BlockHalf.BOTTOM);
            case 2 -> Blocks.STONE_SLAB.getDefaultState().with(SlabBlock.TYPE, random.nextBoolean() ? SlabType.TOP : SlabType.BOTTOM);
            case 3 -> Blocks.OAK_FENCE.getDefaultState();
            case 4 -> Blocks.COBBLESTONE_WALL.getDefaultState();
            case 5 -> Blocks.WHITE_CARPET.getDefaultState();
            case 6 -> Blocks.SNOW.getDefaultState().with(SnowBlock.LAYERS, 1 + random.nextInt(8));
            case 7 -> Blocks.OAK_FENCE_GATE.getDefaultState().with(FenceGateBlock.FACING, facing).with(FenceGateBlock.OPEN, random.nextBoolean());
            case 8 -> Blocks.SOUL_SAND.getDefaultState();
            case 9 -> Blocks.HONEY_BLOCK.getDefaultState();
            default -> Blocks.AIR.getDefaultState();
        };
    }

    private static BlockPos randomPos(Random random) {
        return new BlockPos(LOW + random.nextInt(HIGH - LOW + 1), FLOOR_Y + 1 + random.nextInt(TOP_Y - FLOOR_Y), LOW + random.nextInt(HIGH - LOW + 1));
    }

    private static double randomIn(Random random) {
        return LOW + 0.5 + random.nextDouble() * (HIGH - LOW);
    }

    private static double randomMove(Random random) {
        return (random.nextDouble() * 2 - 1) * MAX_MOVE;
    }

    private static Vec3d randomHeading(Random random) {
        double reach = random.nextInt(BIG_MOVE_ODDS) == 0 ? MAX_MOVE : WALK;
        return new Vec3d((random.nextDouble() * 2 - 1) * reach, (random.nextDouble() * 2 - 1) * reach, (random.nextDouble() * 2 - 1) * reach);
    }

    // keeps a walking box inside the terrain
    private static Vec3d clamp(TestContext context, Vec3d at) {
        Vec3d low = context.getAbsolute(new Vec3d(LOW + 0.5, FLOOR_Y + 1, LOW + 0.5));
        Vec3d high = context.getAbsolute(new Vec3d(HIGH + 0.5, TOP_Y + 1, HIGH + 0.5));
        return new Vec3d(Math.clamp(at.x, Math.min(low.x, high.x), Math.max(low.x, high.x)), Math.clamp(at.y, low.y, high.y),
                Math.clamp(at.z, Math.min(low.z, high.z), Math.max(low.z, high.z)));
    }

    private static Box cowBox(Vec3d feet) {
        return new Box(feet.x - COW_WIDTH / 2, feet.y, feet.z - COW_WIDTH / 2, feet.x + COW_WIDTH / 2, feet.y + COW_HEIGHT, feet.z + COW_WIDTH / 2);
    }

    private static MobEntity cow(TestContext context) {
        MobEntity cow = context.spawnEntity(EntityType.COW, new Vec3d(3.5, FLOOR_Y + 1, 3.5));
        cow.setAiDisabled(true);
        return cow;
    }

    private static int count(Iterable<VoxelShape> shapes) {
        int n = 0;
        for (VoxelShape ignored : shapes) n++;
        return n;
    }

    private static void floor(TestContext context) {
        for (int x = 0; x < 8; x++)
            for (int z = 0; z < 8; z++)
                context.setBlockState(new BlockPos(x, FLOOR_Y, z), Blocks.STONE.getDefaultState());
    }
}
