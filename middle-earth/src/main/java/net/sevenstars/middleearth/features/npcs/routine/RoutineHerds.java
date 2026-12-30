package net.sevenstars.middleearth.features.npcs.routine;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.entity.passive.AbstractHorseEntity;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.passive.TameableEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.collection.Weighted;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.biome.SpawnSettings;
import net.sevenstars.middleearth.entity.EntityTypeTagsME;
import net.sevenstars.middleearth.entity.goals.FollowHerderGoal;
import net.sevenstars.middleearth.features.world.placed.PlacedBlocks;
import net.sevenstars.middleearth.features.world.placed.PlacedBy;
import net.sevenstars.middleearth.features.world.settlement.HerdBook;
import net.sevenstars.middleearth.features.world.settlement.SettlementRecord;
import net.sevenstars.middleearth.features.world.settlement.SettlementTicks;
import net.sevenstars.middleearth.features.world.settlement.Settlements;
import net.sevenstars.middleearth.features.world.settlement.TickScheduler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;

/**
 * Keeps a site's herd book in step with the animals really on its hunting grounds. Once a day each ground whose whole
 * reach is loaded counts the wild animals nearest it, the count replaces the estimate, and a herd with room on its
 * ground may have one young born beside one of its adults. A ground's capacity is read from its biome when it is first
 * counted. Only animals roaming free count: not penned, named, tamed, ridden, leashed or herded, not in the
 * settlement's own yards and not by a player's building, so no kept animal ever raises a ground's peak.
 */
public final class RoutineHerds {
    /** A ground's hunting reach: the prey search range plus how far a hunter roams from it. */
    static final int GROUND_REACH = HerdBook.CENSUS_REACH;
    // Past the buildings, so yard and green animals are left alone
    static final int SETTLEMENT_MARGIN = 12;
    private static final int BUILD_REACH = 3;
    private static final int BUILD_BELOW = 1;
    private static final int BUILD_ABOVE = 2;

    private RoutineHerds() {}

    static long today(ServerWorld world) {
        return TickScheduler.dayAt(SettlementTicks.timeOfDay(world.getServer()), 0);
    }

    static @Nullable SettlementRecord settlementOf(ServerWorld world, @Nullable BlockPos host) {
        SettlementRecord record = host == null ? null : Settlements.containing(world, host);
        return record == null || record.economy() == null ? null : record;
    }

    /** The book that serves the site: its settlement's, saved with it, or else the site's own. */
    static HerdBook bookOf(RoutineSite site, @Nullable SettlementRecord record) {
        return record != null ? record.economy().work.herds() : site.ownHerds();
    }

    /** Counts the site's grounds and rolls their births, once a day. */
    static void update(ServerWorld world, RoutineSite site, @Nullable SettlementRecord record, long time) {
        long today = today(world);
        if(!site.takeHerdCount(today))
            return;
        List<BlockPos> grounds = site.getGrounds();
        Map<BlockPos, List<AnimalEntity>> wild = new HashMap<>();
        for(BlockPos ground : grounds) {
            if(isCountable(world, ground))
                wild.put(ground, new ArrayList<>());
        }
        for(AnimalEntity animal : site.getGameAnimals(world, time, animal -> isWild(world, site, animal))) {
            List<AnimalEntity> near = wild.get(nearestGround(grounds, animal.getBlockPos()));
            if(near != null)
                near.add(animal);
        }
        Random random = world.getRandom();
        countGrounds(world, bookOf(site, record), wild, today, random::nextDouble);
        if(record != null)
            Settlements.markChanged(world, record);
    }

    /** Counts each ground's wild animals into the book and has the young the census rolls born beside their herds. */
    public static void countGrounds(ServerWorld world, HerdBook book, Map<BlockPos, List<AnimalEntity>> wild, long today, DoubleSupplier roll) {
        Map<BlockPos, Map<Identifier, HerdBook.Tally>> live = new HashMap<>();
        Map<BlockPos, Map<Identifier, List<AnimalEntity>>> adults = new HashMap<>();
        wild.forEach((ground, animals) -> {
            if(!book.hasCapacity(ground))
                book.setCapacity(ground, capacityAt(world, ground));
            live.put(ground, tally(animals, adults.computeIfAbsent(ground, g -> new HashMap<>())));
        });
        for(HerdBook.Birth birth : book.census(live, today, roll))
            bearYoung(world, adults.get(birth.ground()).getOrDefault(birth.kind(), List.of()));
    }

    // Sorts the adults by kind into the given map, and gives each kind's count with its young
    private static Map<Identifier, HerdBook.Tally> tally(List<AnimalEntity> animals, Map<Identifier, List<AnimalEntity>> adults) {
        Map<Identifier, Integer> young = new HashMap<>();
        for(AnimalEntity animal : animals) {
            Identifier kind = Registries.ENTITY_TYPE.getId(animal.getType());
            if(animal.isBaby())
                young.merge(kind, 1, Integer::sum);
            else
                adults.computeIfAbsent(kind, k -> new ArrayList<>()).add(animal);
        }
        Map<Identifier, HerdBook.Tally> tallies = new HashMap<>();
        adults.forEach((kind, seen) -> tallies.put(kind, new HerdBook.Tally(seen.size(), young.getOrDefault(kind, 0))));
        return tallies;
    }

    // What the ground's biome starts a chunk with in hunted kinds, from its own creature spawns, so every biome has one
    private static int capacityAt(ServerWorld world, BlockPos ground) {
        SpawnSettings spawns = world.getBiome(ground).value().getSpawnSettings();
        double hunted = 0;
        int total = 0;
        for(Weighted<SpawnSettings.SpawnEntry> entry : spawns.getSpawnEntries(SpawnGroup.CREATURE).getEntries()) {
            total += entry.weight();
            EntityType<?> type = entry.value().type();
            if(type.isIn(EntityTypeTagsME.GAME) || type.isIn(EntityTypeTagsME.WILD_LIVESTOCK))
                hunted += entry.weight() * (entry.value().minGroupSize() + entry.value().maxGroupSize()) / 2.0;
        }
        return HerdBook.capacity(HerdBook.naturalPerChunk(spawns.getCreatureSpawnProbability(), hunted, total));
    }

    /** True when every chunk the count reaches is ready with its animals loaded; a ground at the edge would be undercounted. */
    public static boolean isCountable(ServerWorld world, BlockPos ground) {
        BlockPos.Mutable corner = new BlockPos.Mutable();
        for(int chunkX = (ground.getX() - GROUND_REACH) >> 4; chunkX <= (ground.getX() + GROUND_REACH) >> 4; chunkX++) {
            for(int chunkZ = (ground.getZ() - GROUND_REACH) >> 4; chunkZ <= (ground.getZ() + GROUND_REACH) >> 4; chunkZ++) {
                if(!RoutineSites.isLoaded(world, chunkX, chunkZ) || !world.shouldTickEntityAt(corner.set(chunkX << 4, ground.getY(), chunkZ << 4)))
                    return false;
            }
        }
        return true;
    }

    private static void bearYoung(ServerWorld world, List<AnimalEntity> mothers) {
        if(mothers.isEmpty())
            return;
        AnimalEntity mother = mothers.get(world.getRandom().nextInt(mothers.size()));
        PassiveEntity child = mother.createChild(world, mother);
        if(child == null)
            return;
        child.setBaby(true);
        child.refreshPositionAndAngles(mother.getX(), mother.getY(), mother.getZ(), mother.getYaw(), 0);
        world.spawnEntityAndPassengers(child);
    }

    private static @Nullable BlockPos nearestGround(List<BlockPos> grounds, BlockPos at) {
        BlockPos best = null;
        double bestDistance = (double) GROUND_REACH * GROUND_REACH;
        for(BlockPos ground : grounds) {
            double distance = ground.getSquaredDistance(at);
            if(distance <= bestDistance) {
                best = ground;
                bestDistance = distance;
            }
        }
        return best;
    }

    /** A wild animal that counts toward a herd: loose game that no herder, pen or player's building keeps. */
    public static boolean isWild(ServerWorld world, @Nullable RoutineSite site, AnimalEntity animal) {
        return isLoose(site, animal) && FollowHerderGoal.herderOf(animal) == null && !isKept(world, site, animal);
    }

    /** The quick part of being game: loose, unnamed, untamed, of a hunted kind and away from the settlement's yards. */
    static boolean isLoose(@Nullable RoutineSite site, AnimalEntity animal) {
        if(!animal.isAlive() || animal.hasPassengers() || animal.hasVehicle() || animal.isLeashed() || animal.hasCustomName())
            return false;
        if(animal instanceof TameableEntity tameable && tameable.isTamed())
            return false;
        if(animal instanceof AbstractHorseEntity mount && mount.isTame())
            return false;
        if(!animal.getType().isIn(EntityTypeTagsME.GAME) && !animal.getType().isIn(EntityTypeTagsME.WILD_LIVESTOCK))
            return false;
        return site == null || Math.hypot(animal.getX() - site.getCenterX(), animal.getZ() - site.getCenterZ()) >= site.getExtent() + SETTLEMENT_MARGIN;
    }

    /** Penned or by a player's building; a site remembers the answer until it next looks around for game. */
    static boolean isKept(ServerWorld world, @Nullable RoutineSite site, AnimalEntity animal) {
        return site != null ? site.isKept(world, animal) : checkKept(world, animal);
    }

    // The slow part: up to 64 block reads for a pen and 196 placed-block lookups for a building
    static boolean checkKept(ServerWorld world, AnimalEntity animal) {
        return RoutineGame.isPenned(animal) || nearPlayerBuild(world, animal.getBlockPos());
    }

    private static boolean nearPlayerBuild(ServerWorld world, BlockPos at) {
        for(BlockPos pos : BlockPos.iterate(at.add(-BUILD_REACH, -BUILD_BELOW, -BUILD_REACH), at.add(BUILD_REACH, BUILD_ABOVE, BUILD_REACH)))
            if(PlacedBlocks.is(world, pos, PlacedBy.PLAYER))
                return true;
        return false;
    }
}
