package net.sevenstars.middleearth.features.world.settlement;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.sevenstars.middleearth.features.world.placed.PlacedBlocks;
import net.sevenstars.middleearth.features.world.placed.PlacedBy;

/**
 * The one gate every NPC block break goes through. Gatherers (miners, woodcutters) take only natural blocks of their
 * tag that nobody placed; a settlement's Builder may also rework what its own settlement built, never a player's
 * blocks. Each task still applies its own limits on top (claim, structures, fluids, surface). Never loads a chunk.
 */
public final class NpcWorldEdits {
    private NpcWorldEdits() {
    }

    /** Whether a gathering NPC may break this natural block. */
    public static boolean mayBreak(ServerWorld world, BlockPos pos, BlockState state, TagKey<Block> natural) {
        return loaded(world, pos) && state.isIn(natural) && !PlacedBlocks.isPlaced(world, pos);
    }

    /** Whether a settlement's Builder, working inside its own claim, may break this block. */
    public static boolean mayRebuild(ServerWorld world, BlockPos pos) {
        return loaded(world, pos) && !PlacedBlocks.is(world, pos, PlacedBy.PLAYER);
    }

    private static boolean loaded(ServerWorld world, BlockPos pos) {
        return world.getChunkManager().getWorldChunk(ChunkSectionPos.getSectionCoord(pos.getX()), ChunkSectionPos.getSectionCoord(pos.getZ())) != null;
    }
}
