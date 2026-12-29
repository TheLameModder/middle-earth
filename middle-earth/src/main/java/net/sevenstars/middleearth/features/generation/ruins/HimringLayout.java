package net.sevenstars.middleearth.features.generation.ruins;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.structure.pool.StructurePool;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;

import java.util.List;

/**
 * The rules HimringAssembler lays the fortress by, set from the structure's JSON: the pools and jigsaw names it reads,
 * and the levels below, each with its rooms, corridors and way on (the stairwell down, or on the last level the vault),
 * how far out it may reach and how many rooms it takes.
 */
public record HimringLayout(RegistryKey<StructurePool> core, RegistryKey<StructurePool> outbuildings, RegistryKey<StructurePool> caps,
                            Identifier door, Identifier stairFoot, Identifier center, List<Level> levels, int levelTries, int maxPieces,
                            int sameRoomMax, int wallClearance, float roomChance, int onwardReach, int breakthroughs, int overlapMin) {

    public record Level(RegistryKey<StructurePool> rooms, RegistryKey<StructurePool> corridors, RegistryKey<StructurePool> onward,
                        int radius, int minRooms, int maxRooms) {
        // here rather than in the outer record, so either class can be loaded first
        static final Codec<RegistryKey<StructurePool>> POOL = RegistryKey.createCodec(RegistryKeys.TEMPLATE_POOL);
        public static final Codec<Level> CODEC = RecordCodecBuilder.<Level>create(i -> i.group(
                POOL.fieldOf("rooms").forGetter(Level::rooms),
                POOL.fieldOf("corridors").forGetter(Level::corridors),
                POOL.fieldOf("onward").forGetter(Level::onward),
                Codec.intRange(1, 512).fieldOf("radius").forGetter(Level::radius),
                Codec.intRange(0, 256).fieldOf("min_rooms").forGetter(Level::minRooms),
                Codec.intRange(0, 256).fieldOf("max_rooms").forGetter(Level::maxRooms)
        ).apply(i, Level::new)).validate(l -> l.minRooms <= l.maxRooms ? DataResult.success(l) : DataResult.error(() -> "min_rooms must not exceed max_rooms"));
    }

    public static final HimringLayout HIMRING = new HimringLayout(pool("core"), pool("outbuildings"), pool("caps"),
            MiddleEarth.id("himring_door"), MiddleEarth.id("himring_stair_foot"), MiddleEarth.id("himring_center"),
            List.of(new Level(pool("l1_rooms"), pool("l1_corridors"), pool("l1_down"), 60, 8, 14),
                    new Level(pool("l2_rooms"), pool("l2_corridors"), pool("l2_down"), 68, 8, 14),
                    new Level(pool("l3_rooms"), pool("l3_corridors"), pool("vault"), 76, 8, 14)),
            6, 70, 2, 3, 0.5f, 18, 2, 5);

    public static final Codec<HimringLayout> CODEC = RecordCodecBuilder.create(i -> i.group(
            Level.POOL.optionalFieldOf("core", HIMRING.core).forGetter(HimringLayout::core),
            Level.POOL.optionalFieldOf("outbuildings", HIMRING.outbuildings).forGetter(HimringLayout::outbuildings),
            Level.POOL.optionalFieldOf("caps", HIMRING.caps).forGetter(HimringLayout::caps),
            Identifier.CODEC.optionalFieldOf("door", HIMRING.door).forGetter(HimringLayout::door),
            Identifier.CODEC.optionalFieldOf("stair_foot", HIMRING.stairFoot).forGetter(HimringLayout::stairFoot),
            Identifier.CODEC.optionalFieldOf("center", HIMRING.center).forGetter(HimringLayout::center),
            Level.CODEC.listOf(1, 16).optionalFieldOf("levels", HIMRING.levels).forGetter(HimringLayout::levels),
            Codec.intRange(1, 64).optionalFieldOf("level_tries", HIMRING.levelTries).forGetter(HimringLayout::levelTries),
            Codec.intRange(1, 1024).optionalFieldOf("max_pieces", HIMRING.maxPieces).forGetter(HimringLayout::maxPieces),
            Codec.intRange(1, 64).optionalFieldOf("same_room_max", HIMRING.sameRoomMax).forGetter(HimringLayout::sameRoomMax),
            Codec.intRange(0, 64).optionalFieldOf("wall_clearance", HIMRING.wallClearance).forGetter(HimringLayout::wallClearance),
            Codec.floatRange(0, 1).optionalFieldOf("room_chance", HIMRING.roomChance).forGetter(HimringLayout::roomChance),
            Codec.intRange(0, 256).optionalFieldOf("onward_reach", HIMRING.onwardReach).forGetter(HimringLayout::onwardReach),
            Codec.intRange(0, 64).optionalFieldOf("breakthroughs", HIMRING.breakthroughs).forGetter(HimringLayout::breakthroughs),
            Codec.intRange(1, 64).optionalFieldOf("overlap_min", HIMRING.overlapMin).forGetter(HimringLayout::overlapMin)
    ).apply(i, HimringLayout::new));

    private static RegistryKey<StructurePool> pool(String name) {
        return RegistryKey.of(RegistryKeys.TEMPLATE_POOL, MiddleEarth.id("himring/" + name));
    }
}
