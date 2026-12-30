package net.sevenstars.middleearth.features.world.placed;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.Event;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.block.BlockState;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.FallingBlockEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.state.property.Properties;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;
import net.sevenstars.middleearth.MiddleEarth;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Remembers which blocks players and settlement Builders put down, so NPC miners, woodcutters and builders leave them
 * alone. The record is a per-chunk attachment, saved with the chunk and never synced. Lookups never load a chunk and
 * never create a record. Set and cleared on the server thread only.
 * <p>
 * Only placing, breaking by a player, pistons and falling blocks keep it current. Anything else that changes a block
 * leaves its flag behind, which only makes NPCs skip that one block.
 */
public final class PlacedBlocks {
    public static final AttachmentType<PlacedRecord> RECORD = AttachmentRegistry.create(MiddleEarth.id("placed_blocks"),
        builder -> builder.persistent(PlacedRecord.CODEC));
    /** On a falling block that left a player-placed spot, so the flag lands with it. */
    public static final AttachmentType<Boolean> FELL_FROM_PLAYER = AttachmentRegistry.create(MiddleEarth.id("fell_from_player"),
        builder -> builder.persistent(Codec.BOOL));

    private PlacedBlocks() {
    }

    /** Clearing a broken block's flags runs after every other break listener, so they all still see who placed it. */
    public static final Identifier CLEAR_PHASE = MiddleEarth.id("placed_record");

    public static void register() {
        PlacedCommands.register();
        PlayerBlockBreakEvents.AFTER.addPhaseOrdering(Event.DEFAULT_PHASE, CLEAR_PHASE);
        PlayerBlockBreakEvents.AFTER.register(CLEAR_PHASE, (world, player, pos, state, blockEntity) -> {
            if (world instanceof ServerWorld server) onBroken(server, pos, state);
        });
    }

    /** Whether the block was put there by that kind of placer. False when the chunk isn't loaded. */
    public static boolean is(World world, BlockPos pos, PlacedBy by) {
        PlacedRecord record = recordAt(world, pos);
        return record != null && record.get(by, ChunkSectionPos.getSectionCoord(pos.getY()), index(pos));
    }

    /** Whether anyone (player or settlement) put the block there. */
    public static boolean isPlaced(World world, BlockPos pos) {
        PlacedRecord record = recordAt(world, pos);
        if (record == null) return false;
        int sectionY = ChunkSectionPos.getSectionCoord(pos.getY());
        int index = index(pos);
        return record.get(PlacedBy.PLAYER, sectionY, index) || record.get(PlacedBy.SETTLEMENT, sectionY, index);
    }

    public static void mark(World world, BlockPos pos, PlacedBy by) {
        WorldChunk chunk = loadedChunk(world, pos);
        if (chunk == null) return;
        PlacedRecord record = chunk.getAttachedOrCreate(RECORD, PlacedRecord::new);
        if (record.set(by, ChunkSectionPos.getSectionCoord(pos.getY()), index(pos))) chunk.markNeedsSaving();
    }

    public static void clear(World world, BlockPos pos, PlacedBy by) {
        WorldChunk chunk = loadedChunk(world, pos);
        PlacedRecord record = chunk == null ? null : chunk.getAttached(RECORD);
        if (record == null || !record.clear(by, ChunkSectionPos.getSectionCoord(pos.getY()), index(pos))) return;
        if (record.isEmpty()) chunk.removeAttached(RECORD);
        else chunk.markNeedsSaving();
    }

    public static void clearAll(World world, BlockPos pos) {
        clear(world, pos, PlacedBy.PLAYER);
        clear(world, pos, PlacedBy.SETTLEMENT);
    }

    /** A player (or a dispenser) put this block down: flags it and, for beds, doors and tall plants, its other half. */
    public static void onPlaced(World world, BlockPos pos, BlockState state) {
        mark(world, pos, PlacedBy.PLAYER);
        BlockPos other = otherHalf(pos, state);
        if (other != null) mark(world, other, PlacedBy.PLAYER);
    }

    /** A player broke the block: its flags, and its other half's, go. */
    public static void onBroken(World world, BlockPos pos, BlockState state) {
        clearAll(world, pos);
        BlockPos other = otherHalf(pos, state);
        if (other != null) clearAll(world, other);
    }

    /** The flagged spots a sapling growing at {@code pos} may turn into a tree: the 3x3 around it, for 2x2 trees. */
    public static List<BlockPos> saplingsAt(World world, BlockPos pos, BlockState sapling) {
        List<BlockPos> spots = new ArrayList<>();
        for (BlockPos at : BlockPos.iterate(pos.add(-1, 0, -1), pos.add(1, 0, 1))) {
            if (world.getBlockState(at).isOf(sapling.getBlock()) && isPlaced(world, at)) spots.add(at.toImmutable());
        }
        return spots;
    }

    /** A sapling grew: spots it turned into tree are natural now, so the tree is felled and gathered like any other. */
    public static void onSaplingGrown(World world, List<BlockPos> spots, BlockState sapling) {
        for (BlockPos at : spots) {
            if (!world.getBlockState(at).isOf(sapling.getBlock())) clearAll(world, at);
        }
    }

    /** A piston is about to move these blocks one step toward {@code toward} and destroy the broken ones. */
    public static void onPistonMove(World world, List<BlockPos> moved, List<BlockPos> broken, Direction toward) {
        if (world.isClient()) return;
        for (BlockPos pos : broken) clearAll(world, pos);
        if (moved.isEmpty()) return;
        boolean[] player = new boolean[moved.size()];
        boolean[] settlement = new boolean[moved.size()];
        for (int i = 0; i < moved.size(); i++) {
            BlockPos pos = moved.get(i);
            player[i] = is(world, pos, PlacedBy.PLAYER);
            settlement[i] = is(world, pos, PlacedBy.SETTLEMENT);
            if (player[i] || settlement[i]) clearAll(world, pos);
        }
        for (int i = 0; i < moved.size(); i++) {
            BlockPos to = moved.get(i).offset(toward);
            if (player[i]) mark(world, to, PlacedBy.PLAYER);
            if (settlement[i]) mark(world, to, PlacedBy.SETTLEMENT);
        }
    }

    /** A block started falling from {@code from}: a player-placed one takes its flag along. */
    public static void onFall(World world, BlockPos from, @Nullable FallingBlockEntity falling) {
        if (falling == null || world.isClient() || !is(world, from, PlacedBy.PLAYER)) return;
        clearAll(world, from);
        falling.setAttached(FELL_FROM_PLAYER, true);
    }

    /** A falling block set itself down at {@code at}. */
    public static void onLanded(World world, BlockPos at, FallingBlockEntity falling) {
        if (!world.isClient() && Boolean.TRUE.equals(falling.getAttached(FELL_FROM_PLAYER))) mark(world, at, PlacedBy.PLAYER);
    }

    private static @Nullable BlockPos otherHalf(BlockPos pos, BlockState state) {
        if (state.contains(Properties.DOUBLE_BLOCK_HALF))
            return state.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER ? pos.up() : pos.down();
        if (state.contains(Properties.BED_PART) && state.contains(Properties.HORIZONTAL_FACING)) {
            Direction facing = state.get(Properties.HORIZONTAL_FACING);
            return pos.offset(state.get(Properties.BED_PART) == BedPart.FOOT ? facing : facing.getOpposite());
        }
        return null;
    }

    private static @Nullable PlacedRecord recordAt(World world, BlockPos pos) {
        WorldChunk chunk = loadedChunk(world, pos);
        return chunk == null ? null : chunk.getAttached(RECORD);
    }

    private static @Nullable WorldChunk loadedChunk(World world, BlockPos pos) {
        if (!(world instanceof ServerWorld server)) return null;
        return server.getChunkManager().getWorldChunk(ChunkSectionPos.getSectionCoord(pos.getX()), ChunkSectionPos.getSectionCoord(pos.getZ()));
    }

    private static int index(BlockPos pos) {
        return PlacedPlane.index(pos.getX(), pos.getY(), pos.getZ());
    }
}
