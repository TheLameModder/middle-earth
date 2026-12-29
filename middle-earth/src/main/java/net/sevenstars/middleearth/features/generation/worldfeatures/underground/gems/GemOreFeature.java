package net.sevenstars.middleearth.features.generation.worldfeatures.underground.gems;

import net.sevenstars.middleearth.block.special.gems.GemKind;
import net.sevenstars.middleearth.block.special.gems.GemOreBlock;
import net.sevenstars.middleearth.block.special.gems.GemOreStone;
import net.sevenstars.middleearth.block.registration.NatureBlockRegistryME;

import it.unimi.dsi.fastutil.longs.LongArrayFIFOQueue;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongLinkedOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.util.Util;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.gen.feature.Feature;
import net.minecraft.world.gen.feature.util.FeatureContext;

/**
 * Hides gems beside host ore clusters, a set number per chunk. The host set's iteration order decides the cluster
 * order and so which rock each random draw lands on; it stays a HashSet so chunks generate as before, while lookups,
 * queues and lists use primitive collections.
 */
public class GemOreFeature extends Feature<GemOreFeatureConfig> {
    public GemOreFeature() {
        super(GemOreFeatureConfig.CODEC);
    }

    @Override
    public boolean generate(FeatureContext<GemOreFeatureConfig> context) {
        GemOreFeatureConfig config = context.getConfig();
        StructureWorldAccess world = context.getWorld();
        Random random = context.getRandom();
        ChunkPos chunk = new ChunkPos(context.getOrigin());

        if (config.region().isPresent() && !surfaceInRegion(world, chunk, config)) {
            return false;
        }

        int minY = Math.max(config.minY(), world.getBottomY());
        int maxY = Math.min(config.maxY(), world.getTopYInclusive());
        if (minY > maxY) {
            return false;
        }

        Set<Block> targets = new HashSet<>(config.targets());
        Set<Long> hosts = new HashSet<>();
        LongOpenHashSet hostLookup = new LongOpenHashSet();
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int x = chunk.getStartX(); x <= chunk.getEndX(); x++) {
            for (int z = chunk.getStartZ(); z <= chunk.getEndZ(); z++) {
                for (int y = minY; y <= maxY; y++) {
                    pos.set(x, y, z);
                    if (targets.contains(world.getBlockState(pos).getBlock())) {
                        hosts.add(pos.asLong());
                        hostLookup.add(pos.asLong());
                    }
                }
            }
        }

        int wanted = config.minPerChunk() + random.nextInt(Math.max(1, config.maxPerChunk() - config.minPerChunk() + 1));
        if (wanted <= 0 || hosts.isEmpty()) {
            return false;
        }
        List<LongArrayList> rocks = new ArrayList<>();
        BlockPos.Mutable next = new BlockPos.Mutable();
        for (LongArrayList cluster : clusters(hosts, hostLookup)) {
            LongArrayList rock = rockAround(world, cluster, hostLookup, chunk, next);
            if (!rock.isEmpty()) {
                rocks.add(rock);
            }
        }
        Util.shuffle(rocks, random);
        LongOpenHashSet taken = new LongOpenHashSet();
        int placed = 0;
        while (placed < wanted && !rocks.isEmpty()) {
            for (int i = 0; i < rocks.size() && placed < wanted; i++) {
                if (placeOne(world, rocks.get(i), taken, config, random)) {
                    placed++;
                }
            }
            rocks.removeIf(LongArrayList::isEmpty);
        }
        return placed > 0;
    }

    private static boolean placeOne(StructureWorldAccess world, LongArrayList rock, LongOpenHashSet taken,
                                    GemOreFeatureConfig config, Random random) {
        while (!rock.isEmpty()) {
            long key = rock.removeLong(random.nextInt(rock.size()));
            if (!taken.add(key)) {
                continue;
            }
            BlockPos gemPos = BlockPos.fromLong(key);
            GemOreStone stone = GemOreStone.of(world.getBlockState(gemPos).getBlock());
            if (stone == null) {
                continue;
            }
            world.setBlockState(gemPos, NatureBlockRegistryME.GEM_ORE.getDefaultState()
                .with(GemOreBlock.GEM, config.gem())
                .with(GemOreBlock.STONE, stone), Block.NOTIFY_LISTENERS);
            return true;
        }
        return false;
    }

    private static boolean surfaceInRegion(StructureWorldAccess world, ChunkPos chunk, GemOreFeatureConfig config) {
        int x = chunk.getCenterX();
        int z = chunk.getCenterZ();
        int surfaceY = world.getTopY(Heightmap.Type.WORLD_SURFACE_WG, x, z) - 1;
        return world.getBiome(new BlockPos(x, surfaceY, z)).isIn(config.region().get());
    }

    // hosts gives the order clusters start in; lookup answers membership without boxing
    private static List<LongArrayList> clusters(Set<Long> hosts, LongOpenHashSet lookup) {
        List<LongArrayList> clusters = new ArrayList<>();
        LongOpenHashSet seen = new LongOpenHashSet();
        LongArrayFIFOQueue queue = new LongArrayFIFOQueue();
        for (Long start : hosts) {
            if (!seen.add(start.longValue())) {
                continue;
            }
            LongArrayList cluster = new LongArrayList();
            queue.enqueue(start);
            while (!queue.isEmpty()) {
                long current = queue.dequeueLong();
                cluster.add(current);
                enqueueNeighbours(current, lookup, seen, queue);
            }
            clusters.add(cluster);
        }
        return clusters;
    }

    private static void enqueueNeighbours(long current, LongOpenHashSet lookup, LongOpenHashSet seen, LongArrayFIFOQueue queue) {
        int x = BlockPos.unpackLongX(current), y = BlockPos.unpackLongY(current), z = BlockPos.unpackLongZ(current);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                for (int dz = -1; dz <= 1; dz++) {
                    long next = BlockPos.asLong(x + dx, y + dy, z + dz);
                    if (lookup.contains(next) && seen.add(next)) {
                        queue.enqueue(next);
                    }
                }
            }
        }
    }

    /** Stone blocks touching a cluster, inside the chunk, that a gem can replace. */
    private static final Direction[] SIDES = Direction.values();

    private static LongArrayList rockAround(StructureWorldAccess world, LongArrayList cluster, LongOpenHashSet hosts, ChunkPos chunk,
                                            BlockPos.Mutable next) {
        LongLinkedOpenHashSet rock = new LongLinkedOpenHashSet();
        for (int i = 0; i < cluster.size(); i++) {
            long member = cluster.getLong(i);
            int x = BlockPos.unpackLongX(member), y = BlockPos.unpackLongY(member), z = BlockPos.unpackLongZ(member);
            for (Direction side : SIDES) {
                next.set(x + side.getOffsetX(), y + side.getOffsetY(), z + side.getOffsetZ());
                long key = next.asLong();
                if (hosts.contains(key) || next.getX() >> 4 != chunk.x || next.getZ() >> 4 != chunk.z
                    || world.isOutOfHeightLimit(next) || GemOreStone.of(world.getBlockState(next).getBlock()) == null) {
                    continue;
                }
                rock.add(key);
            }
        }
        return new LongArrayList(rock);
    }
}
