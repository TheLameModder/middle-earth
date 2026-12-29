package net.sevenstars.middleearth.features.khand;

import com.mojang.serialization.Codec;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.fluid.FluidState;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.DefaultFeatureConfig;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

/**
 * A small sandstone butte on the Khand uplands: a flat-topped outcrop with steep, slightly stepped sides in
 * sandstone, smooth sandstone and terracotta bands, rooted below the lowest ground under it so it never overhangs.
 * It only rises from dry, level dirt or sandstone, never out of water.
 */
public class KhandButte extends Feature<DefaultFeatureConfig> {
    public static final int MAX_UNEVEN = 3;
    private static final int ROOT = 4;
    private static final int MIN_HEIGHT = 6, HEIGHT_SPREAD = 9;
    private static final double MIN_RADIUS = 4, RADIUS_SPREAD = 5;
    private static final int STEPS = 3;
    private static final double STEP_INSET = 0.12;
    private static final int BAND_CYCLE = 6, PHASES = 8;
    // a feature may write up to 15 blocks from its origin
    private static final int MAX_REACH = 14;

    public KhandButte(Codec<DefaultFeatureConfig> codec) {
        super(codec);
    }

    @Override
    public boolean generate(FeatureContext<DefaultFeatureConfig> context) {
        StructureWorldAccess world = context.getWorld();
        Random random = context.getRandom();
        BlockPos o = context.getOrigin();
        int phase = random.nextInt(PHASES);
        int height = MIN_HEIGHT + random.nextInt(HEIGHT_SPREAD);
        double radius = MIN_RADIUS + random.nextDouble() * RADIUS_SPREAD;
        int reach = Math.min(MAX_REACH, (int) Math.ceil(radius * 1.2) + 1);

        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int dx = -reach; dx <= reach; dx += reach) {
            for (int dz = -reach; dz <= reach; dz += reach) {
                int y = world.getTopY(Heightmap.Type.OCEAN_FLOOR_WG, o.getX() + dx, o.getZ() + dz) - 1;
                low = Math.min(low, y);
                high = Math.max(high, y);
            }
        }
        BlockPos footing = new BlockPos(o.getX(), low, o.getZ());
        if (!canRise(world.getBlockState(footing), world.getFluidState(footing.up()), high - low)) return false;
        build(world, o, low, height, radius, reach, phase);
        return true;
    }

    /** Whether a butte may stand on this ground: dirt or sandstone, nothing wet above it, and level enough. */
    public static boolean canRise(BlockState ground, FluidState above, int unevenness) {
        if (unevenness > MAX_UNEVEN || !above.isEmpty()) return false;
        return ground.isIn(BlockTags.DIRT) || ground.isOf(Blocks.SANDSTONE);
    }

    private static void build(StructureWorldAccess world, BlockPos o, int ground, int height, double radius, int reach, int phase) {
        BlockPos.Mutable p = new BlockPos.Mutable();
        for (int y = ground - ROOT; y <= ground + height; y++) {
            double t = Math.max(0, (y - ground) / (double) height);
            double r = radius * (1 - STEP_INSET * Math.floor(t * STEPS));
            for (int dx = -reach; dx <= reach; dx++) {
                for (int dz = -reach; dz <= reach; dz++) {
                    if (Math.sqrt(dx * dx + dz * dz) > edge(r, dx, dz, y, phase)) continue;
                    p.set(o.getX() + dx, y, o.getZ() + dz);
                    if (replaceable(world.getBlockState(p))) world.setBlockState(p, stratum(y, phase), Block.NOTIFY_LISTENERS);
                }
            }
        }
    }

    /** The butte's ragged outline at this height: its radius wobbled by two sine lobes around the compass. */
    private static double edge(double r, int dx, int dz, int y, int phase) {
        double angle = Math.atan2(dz, dx);
        return r + 0.9 * Math.sin(angle * 3 + phase) + 0.5 * Math.sin(angle * 7 + y * 0.3);
    }

    private static BlockState stratum(int y, int phase) {
        int band = MathHelper.floorMod(y + phase, BAND_CYCLE);
        return band < 3 ? Blocks.SANDSTONE.getDefaultState() : band < 5 ? Blocks.SMOOTH_SANDSTONE.getDefaultState()
                : Blocks.TERRACOTTA.getDefaultState();
    }

    /** Ground and loose blocks the butte may fill; anything holding water or lava is left alone. */
    public static boolean replaceable(BlockState s) {
        if (!s.getFluidState().isEmpty()) return false;
        return s.isAir() || s.isReplaceable() || s.isIn(BlockTags.DIRT) || s.isIn(BlockTags.SAND) || s.isOf(Blocks.SANDSTONE)
                || s.isOf(Blocks.GRAVEL) || s.isIn(BlockTags.BASE_STONE_OVERWORLD);
    }
}
