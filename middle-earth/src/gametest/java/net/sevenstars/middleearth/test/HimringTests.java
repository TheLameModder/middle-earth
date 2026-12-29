package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.JigsawBlock;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtSizeTracker;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.resource.Resource;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.structure.StructureTemplateManager;
import net.minecraft.structure.pool.EmptyPoolElement;
import net.minecraft.structure.pool.StructurePool;
import net.minecraft.structure.pool.StructurePoolElement;
import net.minecraft.test.TestContext;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.GameMode;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.special.ruintraps.RuinTrapBlocks;
import net.sevenstars.middleearth.block.special.ruintraps.WaterCurrentBlock;
import net.sevenstars.middleearth.entity.EntitiesME;
import net.sevenstars.middleearth.entity.ghost.HimringGhostEntity;
import net.sevenstars.middleearth.features.generation.ruins.HimringBreakthroughPiece;

import java.io.IOException;
import java.io.InputStream;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/** Himring's hazards: only a blow or shot from a blade of elven make hurts a ghost, the drowned passages' currents
 * push swimmers and can be bucketed like water, a breakthrough shaft is only opened over deep, sealed water, and the
 * keep's stair and the well shaft drop from the surface at the surface's own turn. */
public class HimringTests {
    private static final float BLOW = 4f;
    private static final int CURRENT_TICKS = 60;
    private static final double CURRENT_MIN_DRIFT = 0.5;

    // breakthrough test bed, relative: a 3 x 3 pool three deep under a rock layer and a floor, walled in stone
    private static final int BED = 4;
    private static final int POOL_TOP = 3;
    private static final int FLOOR = 5;
    private static final int HEAD = 7;

    private static final Identifier CORE = MiddleEarth.id("himring/core");
    private static final Set<Identifier> DROPS = Set.of(MiddleEarth.id("himring/well_shaft"), MiddleEarth.id("himring/keep_stair"));
    private static final Set<String> JOINTS = Set.of("rollable", "aligned");

    @GameTest
    public void ghostIgnoresOrdinaryBlades(TestContext context) {
        HimringGhostEntity ghost = ghost(context);
        PlayerEntity player = armed(context, GameMode.SURVIVAL, new ItemStack(Items.IRON_SWORD));
        hit(context, ghost, context.getWorld().getDamageSources().playerAttack(player));
        context.assertTrue(ghost.getHealth() == ghost.getMaxHealth(), "an iron sword hurt a ghost");
        context.complete();
    }

    @GameTest
    public void ghostFeelsElvenBlades(TestContext context) {
        HimringGhostEntity ghost = ghost(context);
        PlayerEntity player = armed(context, GameMode.SURVIVAL, bane());
        hit(context, ghost, context.getWorld().getDamageSources().playerAttack(player));
        context.assertTrue(ghost.getHealth() < ghost.getMaxHealth(), "an elven blade did not hurt a ghost");
        context.assertTrue(ghost.isRoused(), "a struck ghost was not roused");
        context.complete();
    }

    @GameTest
    public void ghostIgnoresThornsEvenWithABane(TestContext context) {
        HimringGhostEntity ghost = ghost(context);
        PlayerEntity player = armed(context, GameMode.SURVIVAL, bane());
        hit(context, ghost, context.getWorld().getDamageSources().thorns(player));
        context.assertTrue(ghost.getHealth() == ghost.getMaxHealth(), "thorns hurt a ghost");
        context.complete();
    }

    @GameTest
    public void creativeBlowsDoNotRouse(TestContext context) {
        HimringGhostEntity ghost = ghost(context);
        PlayerEntity player = armed(context, GameMode.CREATIVE, new ItemStack(Items.IRON_SWORD));
        hit(context, ghost, context.getWorld().getDamageSources().playerAttack(player));
        context.assertTrue(!ghost.isRoused(), "a creative player's blow roused a ghost");
        context.complete();
    }

    @GameTest
    public void currentBucketsLikeWater(TestContext context) {
        BlockPos pos = new BlockPos(1, 2, 1);
        context.setBlockState(pos, current(Direction.EAST));
        BlockPos abs = context.getAbsolutePos(pos);
        ServerWorld world = context.getWorld();
        WaterCurrentBlock block = (WaterCurrentBlock) RuinTrapBlocks.WATER_CURRENT;
        ItemStack bucket = block.tryDrainFluid(null, world, abs, world.getBlockState(abs));
        context.assertTrue(bucket.isOf(Items.WATER_BUCKET), "draining a current gave " + bucket);
        context.assertTrue(world.getBlockState(abs).isAir(), "a drained current left " + world.getBlockState(abs));
        context.complete();
    }

    @GameTest(maxTicks = CURRENT_TICKS + 20)
    public void currentCarriesWhatSwimsInIt(TestContext context) {
        // a sealed one-high channel of current running east, so nothing can float clear of it
        for (int x = 0; x <= 7; x++) {
            for (int z = 1; z <= 3; z++) {
                for (int y = 1; y <= 3; y++) context.setBlockState(new BlockPos(x, y, z), Blocks.STONE.getDefaultState());
            }
        }
        for (int x = 1; x <= 6; x++) context.setBlockState(new BlockPos(x, 2, 2), current(Direction.EAST));
        ItemEntity drifter = new ItemEntity(context.getWorld(), 0, 0, 0, new ItemStack(Items.STICK));
        BlockPos start = context.getAbsolutePos(new BlockPos(1, 2, 2));
        drifter.refreshPositionAndAngles(start.getX() + 0.5, start.getY() + 0.1, start.getZ() + 0.5, 0, 0);
        drifter.setVelocity(0, 0, 0);
        drifter.setPickupDelayInfinite();
        context.getWorld().spawnEntity(drifter);
        double fromX = drifter.getX();
        double fromZ = drifter.getZ();
        Direction flow = context.getBlockState(new BlockPos(1, 2, 2)).get(WaterCurrentBlock.FACING);
        context.runAtTick(CURRENT_TICKS, () -> {
            double moved = (drifter.getX() - fromX) * flow.getOffsetX() + (drifter.getZ() - fromZ) * flow.getOffsetZ();
            context.assertTrue(moved > CURRENT_MIN_DRIFT, "the current moved a floating stick only " + moved);
            context.complete();
        });
    }

    @GameTest
    public void breakthroughOpensOverSealedDeepWater(TestContext context) {
        bed(context, Blocks.WATER.getDefaultState());
        breakthrough(context);
        context.assertTrue(state(context, 2, FLOOR, 2).isOf(RuinTrapBlocks.ROTTEN_FLOOR), "no rotten floor over sealed deep water");
        context.assertTrue(state(context, 2, POOL_TOP + 1, 2).isAir(), "the shaft was not opened down to the water");
        context.complete();
    }

    @GameTest
    public void breakthroughCountsCurrentsAsWater(TestContext context) {
        bed(context, current(Direction.NORTH));
        breakthrough(context);
        context.assertTrue(state(context, 2, FLOOR, 2).isOf(RuinTrapBlocks.ROTTEN_FLOOR), "a drowned passage's current did not count as water");
        context.complete();
    }

    @GameTest
    public void breakthroughSkipsAShaftThatWouldLeak(TestContext context) {
        bed(context, Blocks.WATER.getDefaultState());
        // lava in the rock beside the shaft, between the floor and the water
        context.setBlockState(new BlockPos(0, POOL_TOP + 1, 2), Blocks.LAVA.getDefaultState());
        breakthrough(context);
        assertUntouched(context, "beside lava");
        context.complete();
    }

    @GameTest
    public void breakthroughSkipsShallowWater(TestContext context) {
        bed(context, Blocks.WATER.getDefaultState());
        for (int x = 1; x <= 3; x++) {
            for (int z = 1; z <= 3; z++) context.setBlockState(new BlockPos(x, 1, z), Blocks.STONE.getDefaultState());
        }
        breakthrough(context);
        assertUntouched(context, "over two-deep water");
        context.complete();
    }

    // an aligned joint lets each drop meet the surface at one turn only, the surface's own
    @GameTest
    public void shaftAndStairJoinAtTheSurfacesTurn(TestContext context) {
        ServerWorld world = context.getWorld();
        StructureTemplateManager manager = world.getStructureTemplateManager();
        Registry<StructurePool> pools = world.getRegistryManager().getOrThrow(RegistryKeys.TEMPLATE_POOL);
        Random random = Random.create(0L);
        int joins = 0, drops = 0;
        for (StructurePoolElement core : elements(context, pools, CORE, random))
            for (BlockRotation turn : BlockRotation.values())
                for (StructureTemplate.JigsawBlockInfo door : core.getStructureBlockInfos(manager, BlockPos.ORIGIN, turn, random)) {
                    if (!DROPS.contains(door.pool().getValue())) continue;
                    drops++;
                    for (StructurePoolElement child : elements(context, pools, door.pool().getValue(), random))
                        for (BlockRotation childTurn : BlockRotation.values())
                            for (StructureTemplate.JigsawBlockInfo other : child.getStructureBlockInfos(manager, BlockPos.ORIGIN, childTurn, random)) {
                                if (!JigsawBlock.attachmentMatches(door, other)) continue;
                                context.assertTrue(childTurn == turn, door.pool().getValue() + " joins a " + turn + " surface at " + childTurn);
                                joins++;
                            }
                }
        context.assertTrue(drops > 0 && joins == drops, drops + " drops found " + joins + " ways to join");
        context.complete();
    }

    // the joint is read by name, and a name the game doesn't know falls back to rollable
    @GameTest(maxTicks = 100)
    public void everyHimringJigsawNamesARealJoint(TestContext context) throws IOException {
        Map<Identifier, Resource> templates = context.getWorld().getServer().getResourceManager()
                .findResources("structure/himring", id -> id.getNamespace().equals(MiddleEarth.MOD_ID) && id.getPath().endsWith(".nbt"));
        context.assertTrue(!templates.isEmpty(), "no Himring templates found");
        Set<String> bad = new TreeSet<>();
        for (Map.Entry<Identifier, Resource> template : templates.entrySet()) {
            try (InputStream in = template.getValue().getInputStream()) {
                for (NbtElement block : NbtIo.readCompressed(in, NbtSizeTracker.ofUnlimitedBytes()).getListOrEmpty("blocks")) {
                    String joint = ((NbtCompound) block).getCompoundOrEmpty("nbt").getString("joint", "");
                    if (!joint.isEmpty() && !JOINTS.contains(joint)) bad.add(template.getKey().getPath() + ": " + joint);
                }
            }
        }
        context.assertTrue(bad.isEmpty(), "jigsaws with a joint the game doesn't know: " + bad);
        context.complete();
    }

    private static Set<StructurePoolElement> elements(TestContext context, Registry<StructurePool> pools, Identifier id, Random random) {
        StructurePool pool = pools.getOptionalValue(id).orElse(null);
        context.assertTrue(pool != null, "no template pool " + id);
        Set<StructurePoolElement> all = new LinkedHashSet<>(pool.getElementIndicesInRandomOrder(random));
        all.remove(EmptyPoolElement.INSTANCE);
        return all;
    }

    private static HimringGhostEntity ghost(TestContext context) {
        HimringGhostEntity ghost = context.spawnEntity(EntitiesME.HIMRING_GHOST, new BlockPos(1, 1, 1));
        ghost.setAiDisabled(true);
        return ghost;
    }

    private static PlayerEntity armed(TestContext context, GameMode mode, ItemStack weapon) {
        PlayerEntity player = context.createMockPlayer(mode);
        player.setStackInHand(Hand.MAIN_HAND, weapon);
        return player;
    }

    private static void hit(TestContext context, HimringGhostEntity ghost, DamageSource source) {
        ghost.damage(context.getWorld(), source, BLOW);
    }

    private static ItemStack bane() {
        for (RegistryEntry<Item> entry : Registries.ITEM.iterateEntries(HimringGhostEntity.BANE)) return new ItemStack(entry);
        throw new AssertionError("the ghost_bane tag is empty");
    }

    private static BlockState current(Direction facing) {
        return RuinTrapBlocks.WATER_CURRENT.getDefaultState().with(WaterCurrentBlock.FACING, facing);
    }

    private static void bed(TestContext context, BlockState water) {
        for (int x = 0; x <= BED; x++) {
            for (int z = 0; z <= BED; z++) {
                for (int y = 0; y <= FLOOR; y++) context.setBlockState(new BlockPos(x, y, z), Blocks.STONE.getDefaultState());
                for (int y = FLOOR + 1; y <= HEAD; y++) context.setBlockState(new BlockPos(x, y, z), Blocks.AIR.getDefaultState());
            }
        }
        for (int x = 1; x <= 3; x++) {
            for (int z = 1; z <= 3; z++) {
                for (int y = 1; y <= POOL_TOP; y++) context.setBlockState(new BlockPos(x, y, z), water);
            }
        }
    }

    // a piece over the 3 x 3 pool, so the shaft centred at (2, 2) is its only candidate
    private static void breakthrough(TestContext context) {
        BlockBox overlap = BlockBox.create(context.getAbsolutePos(new BlockPos(1, 1, 1)), context.getAbsolutePos(new BlockPos(3, HEAD, 3)));
        BlockBox chunk = BlockBox.create(context.getAbsolutePos(new BlockPos(-4, 0, -4)), context.getAbsolutePos(new BlockPos(BED + 4, HEAD + 1, BED + 4)));
        int split = context.getAbsolutePos(new BlockPos(0, FLOOR, 0)).getY();
        ServerWorld world = context.getWorld();
        new HimringBreakthroughPiece(overlap, split).generate(world, null, null, world.getRandom(), chunk,
                new ChunkPos(overlap.getCenter()), BlockPos.ORIGIN);
    }

    private static void assertUntouched(TestContext context, String where) {
        for (int x = 1; x <= 3; x++) {
            for (int z = 1; z <= 3; z++) {
                BlockState floor = state(context, x, FLOOR, z);
                context.assertTrue(floor.isOf(Blocks.STONE), "a breakthrough was opened " + where + ": " + floor);
            }
        }
    }

    private static BlockState state(TestContext context, int x, int y, int z) {
        return context.getBlockState(new BlockPos(x, y, z));
    }
}
