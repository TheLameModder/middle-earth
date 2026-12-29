package net.sevenstars.middleearth.features.npcs.ai;

import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.TypeFilter;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.sevenstars.middleearth.entity.ai.brain.MemoryModulesME;
import net.sevenstars.middleearth.features.npcs.NpcEntity;
import net.sevenstars.middleearth.features.world.performance.PerformancePreset;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * How much an NPC thinks, by distance from the nearest player. Full detail close by, reduced detail (a think every 20
 * ticks and short path hops) further out, held in place beyond. Reduced detail does the same work as full, only less
 * often, so its NPCs may be seen; held only starts past the NPC view distance (the tracking range, capped by the server's
 * view distance and broadcast percentage) plus a margin, whatever the preset or load, so nobody watches an NPC freeze.
 * Distances are horizontal, as the game's own tracking is, so a player on a ridge above a village still counts.
 * NPCs that are fighting, fleeing, recently hurt, raiding, hunting, escorting, imprisoned, riding or passing a door always
 * get full detail, and a follower takes its leader's band so a party stays together. Sleepers think every 20 ticks
 * wherever they are. A reduced-detail NPC with an enemy within the preset's detection range, or that a player looks
 * straight at, also gets full detail; held NPCs stay held, so camps far from everyone don't fight unseen.
 * Spectators count as viewers here (they see the NPCs) but are never targets.
 */
public final class NpcDetail {
    public enum Band { FULL, REDUCED, HELD }

    public static final int RECHECK_TICKS = 20;
    public static final int FULL_THINK_TICKS = 2;
    public static final int SLOW_THINK_TICKS = 20;
    public static final int HOP_LENGTH = 16;
    public static final int HURT_TICKS = 20 * 30;
    public static final int TRACKING_CHUNKS = 8;
    public static final int HELD_MARGIN = 16;
    // Furthest a player can reach an NPC to talk or trade, creative included
    public static final int INTERACTION_REACH = 6;
    // About 6 degrees either side of the crosshair
    private static final double LOOK_DOT = 0.995;
    private static final float RADIANS = MathHelper.RADIANS_PER_DEGREE;

    private NpcDetail() {}

    public static Band byDistance(double squaredDistance, PerformancePreset preset, int heldEdge) {
        int full = fullEdge(preset);
        if (squaredDistance <= (double) full * full)
            return Band.FULL;
        if (squaredDistance <= (double) heldEdge * heldEdge)
            return Band.REDUCED;
        return Band.HELD;
    }

    public static int fullEdge(PerformancePreset preset) {
        return Math.max(preset.fullDetailRange, INTERACTION_REACH);
    }

    /** Held starts past what players can see, never inside it; the preset's reduced range is only a floor. */
    public static int heldEdge(PerformancePreset preset, int viewBlocks) {
        return Math.max(preset.reducedDetailRange, viewBlocks + HELD_MARGIN);
    }

    public static int heldEdge(PerformancePreset preset, @Nullable MinecraftServer server) {
        return heldEdge(preset, viewBlocks(server));
    }

    /** How far players see NPCs, in blocks: the tracking range after the broadcast percentage, capped by the view distance. */
    public static int viewBlocks(int trackingBlocks, int viewDistanceChunks) {
        return Math.min(trackingBlocks, viewDistanceChunks * 16);
    }

    public static int viewBlocks(@Nullable MinecraftServer server) {
        if (server == null)
            return TRACKING_CHUNKS * 16;
        return viewBlocks(server.adjustTrackingDistance(TRACKING_CHUNKS * 16), server.getPlayerManager().getViewDistance());
    }

    /** Reduced detail becomes full with an enemy near; held stays held, since nobody is close enough to see the fight. */
    public static Band promote(Band band, boolean enemyNear) {
        return band == Band.REDUCED && enemyNear ? Band.FULL : band;
    }

    /** The band from distance, unless an exception or the party leader's band decides it. */
    public static Band choose(double squaredDistance, PerformancePreset preset, int heldEdge, boolean alwaysFull, @Nullable Band leaderBand) {
        if (alwaysFull)
            return Band.FULL;
        return leaderBand != null ? leaderBand : byDistance(squaredDistance, preset, heldEdge);
    }

    public static Band choose(NpcEntity npc, PerformancePreset preset) {
        if (alwaysFull(npc)) {
            return Band.FULL;
        }
        Band leaderBand = null;
        if (npc.getPartyLeader() != null && npc.getEntityWorld() instanceof ServerWorld world) {
            var leader = world.getEntity(npc.getPartyLeader());
            if (leader instanceof PlayerEntity)
                return Band.FULL;
            if (leader instanceof NpcEntity leaderNpc && leaderNpc.isAlive())
                leaderBand = leaderNpc.getDetail();
        }
        MinecraftServer server = npc.getEntityWorld().getServer();
        int view = viewBlocks(server);
        Band band = choose(nearestPlayerSquared(npc), preset, heldEdge(preset, server), false, leaderBand);
        if (band != Band.REDUCED)
            return band;
        Band promoted = promote(band, enemyNear(npc, preset.detectionRange) || lookedAt(npc, view));
        return promoted;
    }

    /** True when something this NPC may attack is within range. Run once a second per reduced-detail NPC. */
    public static boolean enemyNear(NpcEntity npc, int range) {
        List<LivingEntity> found = new ArrayList<>(1);
        npc.getEntityWorld().collectEntitiesByType(TypeFilter.instanceOf(LivingEntity.class), npc.getBoundingBox().expand(range),
                entity -> entity != npc && entity.isAlive() && npc.canTarget(entity), found, 1);
        return !found.isEmpty();
    }

    /** A player within sight has the NPC near the middle of the screen. A view-direction test, no raycast; once a second. */
    public static boolean lookedAt(NpcEntity npc, int viewBlocks) {
        double reach = (double) viewBlocks * viewBlocks;
        for (PlayerEntity player : npc.getEntityWorld().getPlayers()) {
            double dx = npc.getX() - player.getX();
            double dy = npc.getEyeY() - player.getEyeY();
            double dz = npc.getZ() - player.getZ();
            double squared = dx * dx + dy * dy + dz * dz;
            if (squared > reach || squared < 1)
                continue;
            float yaw = player.getYaw() * RADIANS;
            float pitch = player.getPitch() * RADIANS;
            double along = -dx * MathHelper.sin(yaw) * MathHelper.cos(pitch) - dy * MathHelper.sin(pitch) + dz * MathHelper.cos(yaw) * MathHelper.cos(pitch);
            if (along >= LOOK_DOT * Math.sqrt(squared))
                return true;
        }
        return false;
    }

    public static boolean alwaysFull(NpcEntity npc) {
        return npc.getTarget() != null || npc.getHuntTarget() != null || npc.age - npc.getLastAttackedTime() < HURT_TICKS && npc.getLastAttackedTime() > 0
                || npc.isPrisoner() || npc.isConfined() || npc.isEscorting() || npc.hasVehicle() || npc.hasPassengers() || npc.isPassingDoor()
                || npc.getBrain().hasMemoryModule(MemoryModulesME.FLEEING_FROM) || NpcBrain.isRaidRunning(npc);
    }

    public static double nearestPlayerSquared(NpcEntity npc) {
        return nearestSquared(npc.getX(), npc.getZ(), npc.getEntityWorld().getPlayers());
    }

    /** Horizontal, as entity tracking measures it. */
    public static double nearestSquared(double x, double z, List<? extends PlayerEntity> players) {
        double nearest = Double.MAX_VALUE;
        for (PlayerEntity player : players) {
            double dx = player.getX() - x;
            double dz = player.getZ() - z;
            nearest = Math.min(nearest, dx * dx + dz * dz);
        }
        return nearest;
    }

    /** No player can see this spot: every one is further than the NPC view distance, horizontally. */
    public static boolean isOutOfSight(ServerWorld world, BlockPos pos) {
        double view = viewBlocks(world.getServer());
        return nearestSquared(pos.getX() + 0.5, pos.getZ() + 0.5, world.getPlayers()) > view * view;
    }

    public static int thinkEvery(NpcEntity npc) {
        return npc.isSleeping() || npc.getDetail() == Band.REDUCED ? SLOW_THINK_TICKS : FULL_THINK_TICKS;
    }

    public static boolean mayRequestThink(int age, int lastAskedAt, int thinkEvery) {
        return age - lastAskedAt >= thinkEvery;
    }

    /** A chance per full-detail think, scaled the same way. */
    public static boolean chance(NpcEntity npc, float perFullThink) {
        return npc.getRandom().nextFloat() < perFullThink * thinkEvery(npc) / FULL_THINK_TICKS;
    }

    /** A one-in-n chance per full-detail think, scaled to the ticks a think covers so slower thinkers do it as often per second. */
    public static boolean chance(NpcEntity npc, int oneIn) {
        return hits(npc.getRandom().nextInt(oneIn * FULL_THINK_TICKS), thinkEvery(npc));
    }

    /** A draw from [0, oneIn * baseTicks) hits for a call that covers this many ticks. */
    public static boolean hits(int draw, int coveredTicks) {
        return draw < coveredTicks;
    }
}
