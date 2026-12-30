package net.sevenstars.middleearth.features.world.settlement;

import it.unimi.dsi.fastutil.longs.LongIterator;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.registry.RegistryKey;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructureStart;
import net.minecraft.util.Uuids;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.World;
import net.minecraft.world.chunk.WorldChunk;
import net.minecraft.world.gen.structure.Structure;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.world.structure.StandFill;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

/**
 * Things a settlement owns that live outside its stores. Ownership rides on the entity itself,
 * so a stand that is pushed or knocked about stays the settlement's.
 * Worldgen can't know the settlement, so filled stands carry StandFill's tag until they are claimed:
 * by the survey for stands loaded then, and when a tagged stand loads later, from its own chunk's structure references.
 */
public final class SettlementProperty {
    private static final AttachmentType<UUID> OWNER = AttachmentRegistry.create(MiddleEarth.id("settlement_owned"),
            builder -> builder.persistent(Uuids.CODEC));
    // Late claims per world per tick, and how often and how long to wait for an unloaded start chunk
    private static final int CLAIMS_PER_TICK = 4;
    private static final int RETRY_TICKS = 20 * 30;
    private static final int RETRIES = 10;

    private record Pending(ArmorStandEntity stand, long due, int tries) {}

    // Stands just loaded, and stands waiting on a start chunk, oldest first in each
    private static final class Queues {
        final ArrayDeque<Pending> loaded = new ArrayDeque<>();
        final ArrayDeque<Pending> waiting = new ArrayDeque<>();
    }

    private static final Map<RegistryKey<World>, Queues> PENDING = new HashMap<>();

    private SettlementProperty() {}

    public static void register() {
        ServerEntityEvents.ENTITY_LOAD.register((entity, world) -> {
            if(entity instanceof ArmorStandEntity stand && stand.getCommandTags().contains(StandFill.TEMPLATE_STAND))
                PENDING.computeIfAbsent(world.getRegistryKey(), key -> new Queues()).loaded.add(new Pending(stand, world.getTime(), 0));
        });
        ServerTickEvents.END_WORLD_TICK.register(SettlementProperty::tick);
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> PENDING.clear());
    }

    public static void claim(ArmorStandEntity stand, UUID settlement) {
        stand.setAttached(OWNER, settlement);
    }

    public static Optional<UUID> owner(ArmorStandEntity stand) {
        return Optional.ofNullable(stand.getAttached(OWNER));
    }

    public static void release(ArmorStandEntity stand) {
        stand.removeAttached(OWNER);
    }

    /**
     * Claims every template stand inside the pieces. Only loaded entities are seen and no chunk is loaded;
     * a stand loaded later is claimed when it loads.
     */
    public static int claimTemplateStands(ServerWorld world, List<BlockBox> pieces, UUID settlement) {
        int claimed = 0;
        for(BlockBox piece : pieces) {
            for(ArmorStandEntity stand : world.getEntitiesByClass(ArmorStandEntity.class, Box.from(piece),
                    stand -> stand.getCommandTags().contains(StandFill.TEMPLATE_STAND))) {
                claimOwned(stand, settlement);
                claimed++;
            }
        }
        return claimed;
    }

    private static void claimOwned(ArmorStandEntity stand, UUID settlement) {
        claim(stand, settlement);
        stand.removeCommandTag(StandFill.TEMPLATE_STAND);
    }

    private static void tick(ServerWorld world) {
        Queues queues = PENDING.get(world.getRegistryKey());
        if(queues == null)
            return;
        long time = world.getTime();
        int budget = CLAIMS_PER_TICK;
        while(budget > 0 && !queues.waiting.isEmpty() && queues.waiting.peek().due() <= time) {
            settle(world, queues, queues.waiting.poll(), time);
            budget--;
        }
        while(budget > 0 && !queues.loaded.isEmpty()) {
            settle(world, queues, queues.loaded.poll(), time);
            budget--;
        }
    }

    private static void settle(ServerWorld world, Queues queues, Pending pending, long time) {
        if(claimFromChunk(world, pending.stand()) == Outcome.WAIT && pending.tries() < RETRIES)
            queues.waiting.add(new Pending(pending.stand(), time + RETRY_TICKS, pending.tries() + 1));
    }

    public enum Outcome { DONE, WAIT }

    /**
     * Finds the settlement whose pieces hold the stand, through the structure references of the stand's own chunk.
     * Reads only loaded chunks; WAIT when a referenced start chunk isn't loaded yet.
     */
    public static Outcome claimFromChunk(ServerWorld world, ArmorStandEntity stand) {
        if(stand.isRemoved() || !stand.getCommandTags().contains(StandFill.TEMPLATE_STAND))
            return Outcome.DONE;
        BlockPos pos = stand.getBlockPos();
        WorldChunk chunk = world.getChunkManager().getWorldChunk(pos.getX() >> 4, pos.getZ() >> 4);
        if(chunk == null)
            return Outcome.DONE;
        boolean waiting = false;
        for(Map.Entry<Structure, LongSet> references : chunk.getStructureReferences().entrySet()) {
            for(LongIterator it = references.getValue().iterator(); it.hasNext(); ) {
                long packed = it.nextLong();
                WorldChunk startChunk = world.getChunkManager().getWorldChunk(ChunkPos.getPackedX(packed), ChunkPos.getPackedZ(packed));
                if(startChunk == null) {
                    waiting = true;
                    continue;
                }
                StructureStart start = startChunk.getStructureStart(references.getKey());
                if(start == null || !start.hasChildren() || !inPieces(start, pos))
                    continue;
                SettlementRecord record = Settlements.forStart(world, start);
                if(record != null) {
                    claimOwned(stand, record.id());
                    return Outcome.DONE;
                }
            }
        }
        return waiting ? Outcome.WAIT : Outcome.DONE;
    }

    private static boolean inPieces(StructureStart start, BlockPos pos) {
        if(!start.getBoundingBox().contains(pos))
            return false;
        for(StructurePiece piece : start.getChildren())
            if(piece.getBoundingBox().contains(pos))
                return true;
        return false;
    }
}
