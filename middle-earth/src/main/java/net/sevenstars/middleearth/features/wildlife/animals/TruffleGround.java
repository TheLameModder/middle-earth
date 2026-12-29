package net.sevenstars.middleearth.features.wildlife.animals;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.loot.LootTable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.rule.GameRules;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.world.placed.PlacedBlocks;
import net.sevenstars.middleearth.features.world.placed.PlacedBy;
import net.sevenstars.middleearth.features.world.placed.PlacedBlocks;
import net.sevenstars.middleearth.features.world.placed.PlacedBy;
import org.jetbrains.annotations.Nullable;

/**
 * Where truffles are: open ground in a truffle biome, near the logs of a truffle tree. They are found by digging,
 * never placed as blocks. Each chunk keeps a count of its finds, and gives none after a few until some days pass.
 */
public final class TruffleGround {
    public static final TagKey<Block> GROUND = TagKey.of(RegistryKeys.BLOCK, MiddleEarth.id("truffle_ground"));
    public static final TagKey<Block> TREES = TagKey.of(RegistryKeys.BLOCK, MiddleEarth.id("truffle_trees"));
    public static final TagKey<Biome> BIOMES = TagKey.of(RegistryKeys.BIOME, MiddleEarth.id("truffle_biomes"));
    public static final RegistryKey<LootTable> DIG_LOOT = RegistryKey.of(RegistryKeys.LOOT_TABLE, MiddleEarth.id("gameplay/stoutsnout_truffle_dig"));

    public static final int SEARCH_RADIUS = 12;
    public static final int SAMPLES = 12;
    public static final int TREE_RADIUS = 6;
    /** How far above the ground a truffle tree's log may be. */
    private static final int TREE_HEIGHT = 4;
    public static final int FINDS_PER_CHUNK = 4;
    public static final long RESET_DAYS = 3;
    private static final long DAY_TICKS = 24000;

    /** A chunk's finds, and the day of the last one. */
    public record Digs(int finds, long day) {
        public static final Digs NONE = new Digs(0, 0);
        public static final Codec<Digs> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.optionalFieldOf("finds", 0).forGetter(Digs::finds),
                Codec.LONG.optionalFieldOf("day", 0L).forGetter(Digs::day)
        ).apply(instance, Digs::new));

        /** Finds still counted today: the count lapses once the last find is old enough. */
        public int counted(long today) {
            return today - day >= RESET_DAYS ? 0 : finds;
        }

        public boolean depleted(long today) {
            return counted(today) >= FINDS_PER_CHUNK;
        }

        public Digs found(long today) {
            return new Digs(counted(today) + 1, today);
        }
    }

    public static final AttachmentType<Digs> DIGS = AttachmentRegistry.create(MiddleEarth.id("truffle_digs"),
            builder -> builder.persistent(Digs.CODEC));

    private TruffleGround() {
    }

    public static void register() {
        // class load registers the attachment
    }

    public static long day(ServerWorld world) {
        return world.getTime() / DAY_TICKS;
    }

    public static boolean depleted(ServerWorld world, BlockPos pos) {
        return world.getWorldChunk(pos).getAttachedOrElse(DIGS, Digs.NONE).depleted(day(world));
    }

    public static void recordFind(ServerWorld world, BlockPos pos) {
        WorldChunk chunk = world.getWorldChunk(pos);
        chunk.setAttached(DIGS, chunk.getAttachedOrElse(DIGS, Digs.NONE).found(day(world)));
    }

    /** A few random columns near the forager, in loaded chunks only; the first that is truffle ground, or null. */
    public static @Nullable BlockPos find(ServerWorld world, BlockPos center, Random random) {
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int sample = 0; sample < SAMPLES; sample++) {
            int x = center.getX() + random.nextInt(SEARCH_RADIUS * 2 + 1) - SEARCH_RADIUS;
            int z = center.getZ() + random.nextInt(SEARCH_RADIUS * 2 + 1) - SEARCH_RADIUS;
            if (!loaded(world, x, z)) continue;
            pos.set(x, world.getTopY(Heightmap.Type.MOTION_BLOCKING_NO_LEAVES, x, z) - 1, z);
            if (isGround(world, pos)) return pos.toImmutable();
        }
        return null;
    }

    // the column and every chunk its tree search reaches, so nothing is loaded for it
    private static boolean loaded(ServerWorld world, int x, int z) {
        for (int cx = ChunkSectionPos.getSectionCoord(x - TREE_RADIUS); cx <= ChunkSectionPos.getSectionCoord(x + TREE_RADIUS); cx++)
            for (int cz = ChunkSectionPos.getSectionCoord(z - TREE_RADIUS); cz <= ChunkSectionPos.getSectionCoord(z + TREE_RADIUS); cz++)
                if (!world.isChunkLoaded(cx, cz)) return false;
        return true;
    }

    public static boolean isGround(ServerWorld world, BlockPos pos) {
        return loaded(world, pos.getX(), pos.getZ()) && world.getBlockState(pos).isIn(GROUND) && world.getBiome(pos).isIn(BIOMES) && nearTree(world, pos);
    }

    private static boolean nearTree(ServerWorld world, BlockPos ground) {
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int dy = 1; dy <= TREE_HEIGHT; dy++)
            for (int dx = -TREE_RADIUS; dx <= TREE_RADIUS; dx++)
                for (int dz = -TREE_RADIUS; dz <= TREE_RADIUS; dz++) {
                    pos.set(ground.getX() + dx, ground.getY() + dy, ground.getZ() + dz);
                    if (world.getBlockState(pos).isIn(TREES)) return true;
                }
        return false;
    }

    /** Turned grass shows where a boar has been rooting; never with mob griefing off or on ground a player placed. */
    public static void turn(ServerWorld world, BlockPos pos) {
        if (!world.getGameRules().getValue(GameRules.DO_MOB_GRIEFING) || PlacedBlocks.is(world, pos, PlacedBy.PLAYER)) return;
        BlockState state = world.getBlockState(pos);
        if (state.isOf(Blocks.GRASS_BLOCK) || state.isOf(Blocks.PODZOL))
            world.setBlockState(pos, Blocks.COARSE_DIRT.getDefaultState());
    }
}
