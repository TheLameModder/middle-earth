package net.sevenstars.middleearth.perf.collision;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.block.AbstractBlock;
import net.minecraft.block.BambooBlock;
import net.minecraft.block.BellBlock;
import net.minecraft.block.BigDripleafBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.CactusBlock;
import net.minecraft.block.ComposterBlock;
import net.minecraft.block.FenceGateBlock;
import net.minecraft.block.GrindstoneBlock;
import net.minecraft.block.HoneyBlock;
import net.minecraft.block.HorizontalConnectingBlock;
import net.minecraft.block.LecternBlock;
import net.minecraft.block.MudBlock;
import net.minecraft.block.PaleMossCarpetBlock;
import net.minecraft.block.PitcherCropBlock;
import net.minecraft.block.SculkShriekerBlock;
import net.minecraft.block.ShapeContext;
import net.minecraft.block.ShulkerBoxBlock;
import net.minecraft.block.SnowBlock;
import net.minecraft.block.SoulSandBlock;
import net.minecraft.block.WallBlock;
import net.minecraft.block.WallHangingSignBlock;
import net.minecraft.entity.Entity;
import net.minecraft.entity.vehicle.AbstractMinecartEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.CuboidBlockIterator;
import net.minecraft.util.function.BooleanBiFunction;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.shape.VoxelShape;
import net.minecraft.util.shape.VoxelShapes;
import net.minecraft.world.BlockView;
import net.minecraft.world.World;
import net.minecraft.world.chunk.Chunk;
import net.minecraft.world.chunk.ChunkSection;
import net.sevenstars.middleearth.compat.ModCompat;
import net.sevenstars.middleearth.perf.PerfSettings;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * A moving entity asks the world for the collision shapes of every block its swept box touches, and vanilla looks up
 * each block's state and shape, and allocates its offset shape, on every move. A mob standing or shuffling in place asks
 * about the same blocks tick after tick. Here an entity keeps the shapes from its last two block-bounds (its main move
 * and its step-up check), and reuses them while the same chunk sections hold them, unchanged since: each section counts
 * its block writes, and a section that was unloaded and loaded again is a new object. Only the block part is kept;
 * other entities and the world border are still added fresh by vanilla. Each call still picks, from the kept shapes,
 * exactly those vanilla's walk would have returned for that box, in the same order.
 * <p>
 * Kept only where a block's collision shape depends on nothing but its state and position, and the block doesn't have
 * dynamic bounds. Either its getCollisionShape is one of the vanilla overrides listed below (each read to use neither
 * the world nor the entity), or it keeps the default rule, which is its outline shape asked with no entity: then its
 * getOutlineShape must be a vanilla one that doesn't read the world. Every vanilla outline rule but the shulker box's
 * reads at most the state and position; some offset the shape by position (flowers, bamboo, dripstone), which is fine
 * because kept shapes belong to fixed positions. Fluids, scaffolding, powder snow, moving pistons, shulker boxes and
 * any block a mod gives its own collision or outline rule take vanilla's walk. Minecarts, whose shape context
 * differs, always do.
 * Server thread only. Stands down where Lithium or a replaced chunk system covers the same path.
 * -Dmiddleearth.blockShapeCache=true turns it on; -Dmiddleearth.blockShapeCacheCheck=true also runs vanilla's walk on
 * each reuse and logs the first difference.
 */
public final class BlockShapeCache {
    public static final boolean ENABLED = PerfSettings.flag("blockShapeCache", false) && !ModCompat.LITHIUM
            && !ModCompat.CHUNK_SYSTEM_REPLACED;
    public static final boolean CHECK = PerfSettings.flag("blockShapeCacheCheck", false);
    private static final Logger LOG = LoggerFactory.getLogger("middle-earth/block-shape-cache");
    // vanilla's walk widens the box by this before flooring, then by one block for shapes that reach past their cube
    private static final double EDGE_EPSILON = 1.0E-7;
    private static final int CUBOID_EDGE_ALL = 3;
    private static final int CUBOID_EDGE_TWO = 2;
    private static final int CUBOID_EDGE_ONE = 1;
    // bounds holding more blocks than this (a long fall, a thrown item) take vanilla's walk rather than fill a slot
    private static final int MAX_KEPT_BLOCKS = 512;

    // vanilla classes whose own getCollisionShape reads only the block state (and, for bamboo, the position)
    private static final Set<Class<?>> STATE_ONLY_RULES = Set.of(BambooBlock.class, BellBlock.class,
            BigDripleafBlock.class, CactusBlock.class, ComposterBlock.class, FenceGateBlock.class, GrindstoneBlock.class,
            HoneyBlock.class, HorizontalConnectingBlock.class, LecternBlock.class, MudBlock.class,
            PaleMossCarpetBlock.class, PitcherCropBlock.class, SculkShriekerBlock.class, SnowBlock.class,
            SoulSandBlock.class, WallBlock.class, WallHangingSignBlock.class);
    private static final String SHAPE_DESCRIPTOR =
            "(Lnet/minecraft/class_2680;Lnet/minecraft/class_1922;Lnet/minecraft/class_2338;Lnet/minecraft/class_3726;)Lnet/minecraft/class_265;";
    /** AbstractBlock.getCollisionShape and getOutlineShape (state, world, pos, context) under their names at run time. */
    public static final String COLLISION_SHAPE = runtimeName("method_9549"), OUTLINE_SHAPE = runtimeName("method_9530");
    // the only vanilla outline rule that reads the world (its block entity's lid)
    private static final Set<Class<?>> WORLD_OUTLINES = Set.of(ShulkerBoxBlock.class);
    private static final String VANILLA_PACKAGE = "net.minecraft.";
    private static final ClassValue<Boolean> KEEPABLE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            Class<?> owner = ruleOwner(type, COLLISION_SHAPE);
            if (STATE_ONLY_RULES.contains(owner)) return true;
            if (owner != AbstractBlock.class) return false;
            Class<?> outline = ruleOwner(type, OUTLINE_SHAPE);
            return outline.getName().startsWith(VANILLA_PACKAGE) && !WORLD_OUTLINES.contains(outline);
        }
    };

    // the section write counter is woven with the other tick work; without it nothing can be kept
    private static final boolean COUNTED = SectionWrites.class.isAssignableFrom(ChunkSection.class);
    private static final List<VoxelShape> RESULT = new ArrayList<>();
    private static boolean reportedDifference;

    private BlockShapeCache() {
    }

    /** What an entity carries: its two most recent block-bounds, made on its first move. */
    public interface Holder {
        Slots middleearth$blockShapes();

        void middleearth$setBlockShapes(Slots slots);
    }

    /**
     * The block collision shapes vanilla's walk would return for this entity and box, or null when the cache can't
     * answer (vanilla's walk then runs). The returned list is reused by the next call. Server thread.
     */
    public static Iterable<VoxelShape> lookup(World world, Entity entity, Box box) {
        if (!ENABLED || !(world instanceof ServerWorld server) || entity == null || entity instanceof AbstractMinecartEntity
                || !(entity instanceof Holder holder)) return null;
        Slots slots = holder.middleearth$blockShapes();
        if (slots == null) {
            slots = new Slots();
            holder.middleearth$setBlockShapes(slots);
        }
        return kept(server, slots, box);
    }

    /**
     * The block collision shapes vanilla's walk would return for this box, kept in these slots, or null when they can't
     * be kept here. Whether or not the cache is switched on. Server thread.
     */
    public static Iterable<VoxelShape> kept(ServerWorld world, Slots slots, Box box) {
        if (!COUNTED) return null;
        int minX = MathHelper.floor(box.minX - EDGE_EPSILON) - 1, maxX = MathHelper.floor(box.maxX + EDGE_EPSILON) + 1;
        int minY = MathHelper.floor(box.minY - EDGE_EPSILON) - 1, maxY = MathHelper.floor(box.maxY + EDGE_EPSILON) + 1;
        int minZ = MathHelper.floor(box.minZ - EDGE_EPSILON) - 1, maxZ = MathHelper.floor(box.maxZ + EDGE_EPSILON) + 1;
        if ((long) (maxX - minX + 1) * (maxY - minY + 1) * (maxZ - minZ + 1) > MAX_KEPT_BLOCKS) return null;
        Slot slot = slots.find(world, minX, minY, minZ, maxX, maxY, maxZ);
        if (slot == null) {
            slot = slots.oldest();
            slot.build(world, minX, minY, minZ, maxX, maxY, maxZ);
        }
        return slot.keepable ? slot.pick(box) : null;
    }

    /** The check mode: vanilla's answer is used, and the first time the two differ it is logged. */
    public static Iterable<VoxelShape> checked(Iterable<VoxelShape> kept, Iterable<VoxelShape> vanilla, Box box) {
        List<VoxelShape> expected = new ArrayList<>();
        vanilla.forEach(expected::add);
        if (!reportedDifference && !sameShapes(kept, expected)) {
            reportedDifference = true;
            LOG.warn("Kept block shapes differ from vanilla's for box {}: kept {}, vanilla {}", box, kept, expected);
        }
        return expected;
    }

    /** True when both hold the same shapes in the same order. */
    public static boolean sameShapes(Iterable<VoxelShape> a, List<VoxelShape> b) {
        int i = 0;
        for (VoxelShape shape : a) {
            if (i >= b.size() || VoxelShapes.matchesAnywhere(shape, b.get(i), BooleanBiFunction.NOT_SAME)) return false;
            i++;
        }
        return i == b.size();
    }

    /** True when shapes of this state can be kept: they depend only on the state and its position. */
    public static boolean keepable(BlockState state) {
        Block block = state.getBlock();
        return !block.hasDynamicBounds() && KEEPABLE.get(block.getClass());
    }

    /** True when shapes of blocks of this class can be kept, dynamic bounds aside. */
    public static boolean keepableClass(Class<? extends Block> type) {
        return KEEPABLE.get(type);
    }

    private static String runtimeName(String intermediary) {
        return FabricLoader.getInstance().getMappingResolver().mapMethodName("intermediary", "net.minecraft.class_4970", intermediary, SHAPE_DESCRIPTOR);
    }

    // the class whose shape method (by run-time name) a block uses; an unknown answer counts as the block's own rule
    private static Class<?> ruleOwner(Class<?> type, String name) {
        for (Class<?> c = type; c != null && c != Object.class; c = c.getSuperclass()) {
            try {
                c.getDeclaredMethod(name, BlockState.class, BlockView.class, BlockPos.class, ShapeContext.class);
                return c;
            } catch (NoSuchMethodException e) {
                // declared further up
            }
        }
        LOG.warn("No shape method {} found on {}; its shapes are not kept", name, type.getName());
        return type;
    }

    /** An entity's two most recently used block-bounds. */
    public static final class Slots {
        private final Slot first = new Slot();
        private final Slot second = new Slot();
        private int rebuilds;

        Slot find(ServerWorld world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
            if (first.answers(world, minX, minY, minZ, maxX, maxY, maxZ)) return used(first);
            if (second.answers(world, minX, minY, minZ, maxX, maxY, maxZ)) return used(second);
            return null;
        }

        Slot oldest() {
            rebuilds++;
            return used(first.lastUse <= second.lastUse ? first : second);
        }

        /** How many times these slots read their blocks afresh. */
        public int rebuilds() {
            return rebuilds;
        }

        private Slot used(Slot slot) {
            slot.lastUse = Math.max(first.lastUse, second.lastUse) + 1;
            return slot;
        }
    }

    /** The block shapes found in one block-bounds, and the sections they were read from. */
    static final class Slot {
        long lastUse;
        boolean keepable;
        private ServerWorld world;
        private int minX, minY, minZ, maxX, maxY, maxZ;
        private ChunkSection[] sections = new ChunkSection[8];
        private int[] writes = new int[8];
        private int count;
        private int[] xs = new int[16], ys = new int[16], zs = new int[16];
        private boolean[] fullCube = new boolean[16];
        private VoxelShape[] shapes = new VoxelShape[16];
        private double[] extents = new double[16 * 6];

        boolean answers(ServerWorld world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
            return this.world == world && this.minX == minX && this.minY == minY && this.minZ == minZ
                    && this.maxX == maxX && this.maxY == maxY && this.maxZ == maxZ && sectionsUnchanged();
        }

        void build(ServerWorld world, int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
            this.world = world;
            this.minX = minX;
            this.minY = minY;
            this.minZ = minZ;
            this.maxX = maxX;
            this.maxY = maxY;
            this.maxZ = maxZ;
            recordSections();
            count = 0;
            keepable = readShapes();
        }

        // the shapes vanilla's walk returns for this box, from the kept ones, in the walk's order
        List<VoxelShape> pick(Box box) {
            RESULT.clear();
            VoxelShape boxShape = null;
            for (int i = 0; i < count; i++) {
                if (fullCube[i]) {
                    if (box.intersects(xs[i], ys[i], zs[i], xs[i] + 1, ys[i] + 1, zs[i] + 1)) RESULT.add(shapes[i]);
                    continue;
                }
                int e = i * 6;
                if (!box.intersects(extents[e], extents[e + 1], extents[e + 2], extents[e + 3], extents[e + 4], extents[e + 5])) continue;
                if (boxShape == null) boxShape = VoxelShapes.cuboid(box);
                if (VoxelShapes.matchesAnywhere(shapes[i], boxShape, BooleanBiFunction.AND)) RESULT.add(shapes[i]);
            }
            return RESULT;
        }

        // vanilla's walk over the bounds, keeping every shape it could return; false if any block it reads can't be kept
        private boolean readShapes() {
            CuboidBlockIterator blocks = new CuboidBlockIterator(minX, minY, minZ, maxX, maxY, maxZ);
            BlockPos.Mutable pos = new BlockPos.Mutable();
            while (blocks.step()) {
                int edges = blocks.getEdgeCoordinatesCount();
                if (edges == CUBOID_EDGE_ALL) continue;
                BlockView chunk = world.getChunkAsView(ChunkSectionPos.getSectionCoord(blocks.getX()), ChunkSectionPos.getSectionCoord(blocks.getZ()));
                if (chunk == null) continue;
                pos.set(blocks.getX(), blocks.getY(), blocks.getZ());
                BlockState state = chunk.getBlockState(pos);
                if (edges == CUBOID_EDGE_ONE && !state.exceedsCube() || edges == CUBOID_EDGE_TWO && !state.isOf(Blocks.MOVING_PISTON)) continue;
                if (!BlockShapeCache.keepable(state)) return false;
                keep(pos, state.getCollisionShape(world, pos, ShapeContext.absent()));
            }
            return true;
        }

        private void keep(BlockPos pos, VoxelShape shape) {
            boolean full = shape == VoxelShapes.fullCube();
            VoxelShape placed = shape.offset(pos);
            if (!full && placed.isEmpty()) return;
            grow();
            xs[count] = pos.getX();
            ys[count] = pos.getY();
            zs[count] = pos.getZ();
            fullCube[count] = full;
            shapes[count] = placed;
            if (!full) {
                Box bounds = placed.getBoundingBox();
                int e = count * 6;
                extents[e] = bounds.minX;
                extents[e + 1] = bounds.minY;
                extents[e + 2] = bounds.minZ;
                extents[e + 3] = bounds.maxX;
                extents[e + 4] = bounds.maxY;
                extents[e + 5] = bounds.maxZ;
            }
            count++;
        }

        private void grow() {
            if (count < shapes.length) return;
            int size = shapes.length * 2;
            xs = Arrays.copyOf(xs, size);
            ys = Arrays.copyOf(ys, size);
            zs = Arrays.copyOf(zs, size);
            fullCube = Arrays.copyOf(fullCube, size);
            shapes = Arrays.copyOf(shapes, size);
            extents = Arrays.copyOf(extents, size * 6);
        }

        private void recordSections() {
            int n = sectionSpan();
            if (n > sections.length) {
                sections = new ChunkSection[n];
                writes = new int[n];
            }
            for (int i = 0; i < n; i++) {
                ChunkSection section = sectionAt(i);
                sections[i] = section;
                writes[i] = section == null ? 0 : ((SectionWrites) section).middleearth$writes();
            }
        }

        private boolean sectionsUnchanged() {
            int n = sectionSpan();
            for (int i = 0; i < n; i++) {
                ChunkSection section = sectionAt(i);
                if (section != sections[i]) return false;
                if (section != null && ((SectionWrites) section).middleearth$writes() != writes[i]) return false;
            }
            return true;
        }

        private int sectionSpan() {
            return ((maxX >> 4) - (minX >> 4) + 1) * ((maxY >> 4) - (minY >> 4) + 1) * ((maxZ >> 4) - (minZ >> 4) + 1);
        }

        // the i-th section of the bounds, counting y fastest, then z, then x
        private ChunkSection sectionAt(int i) {
            int ny = (maxY >> 4) - (minY >> 4) + 1, nz = (maxZ >> 4) - (minZ >> 4) + 1;
            return section((minX >> 4) + i / (ny * nz), (minY >> 4) + i % ny, (minZ >> 4) + i / ny % nz);
        }

        // the loaded section at these section coordinates, or null when its chunk isn't loaded or it's outside the world
        private ChunkSection section(int cx, int cy, int cz) {
            if (!(world.getChunkAsView(cx, cz) instanceof Chunk chunk)) return null;
            int index = chunk.sectionCoordToIndex(cy);
            return index < 0 || index >= chunk.getSectionArray().length ? null : chunk.getSection(index);
        }
    }
}
