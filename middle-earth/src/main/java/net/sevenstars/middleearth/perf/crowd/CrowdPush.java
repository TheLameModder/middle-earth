package net.sevenstars.middleearth.perf.crowd;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.predicate.entity.EntityPredicates;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.TypeFilter;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import net.minecraft.world.rule.GameRules;
import net.sevenstars.middleearth.perf.PerfSettings;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

/**
 * Keeps packed crowds (mob farms, full pens) from costing n² a tick.
 * <p>
 * Every living entity runs a cramming step each tick: it asks the world for every pushable entity touching its box,
 * applies the maxEntityCramming damage rule to that list, then pushes each one. In a pile of n that is n² checks and
 * n² pushes. Here, for mobs on the server:
 * <ul>
 * <li>the neighbour search stops after max(maxEntityCramming + 1, crowdLimit) entities, using the world's own limited
 * search;</li>
 * <li>a mob pushes at most crowdLimit neighbours a tick, starting at a different neighbour each tick so that every one
 * is pushed over a few ticks and no direction is favoured;</li>
 * <li>the damage rule is exact. If the shortened list already holds more non-riders than the gamerule, so does the
 * full one. The one case it can't decide (a shortened list with riders in it and too few non-riders) runs the full
 * vanilla search;</li>
 * <li>players are never limited: they run the vanilla step themselves, a mob's push onto a player never counts against
 * the cap, and players touching the box are added when the search stopped before reaching them.</li>
 * </ul>
 * crowdLimit in performance.properties sets the cap; 0, the default, is vanilla. The
 * neighbour list and filter are reused: the cramming step only runs on the server thread, the list is only read until
 * the next search, the filter lets go of its entity straight after the search, and the list is emptied when the server
 * stops.
 */
public final class CrowdPush {
    private static final TypeFilter<Entity, Entity> ANY = TypeFilter.instanceOf(Entity.class);
    private static volatile int limit = Math.max(0, PerfSettings.number("crowdLimit", 0));
    private static final List<Entity> NEIGHBOURS = new ArrayList<>();
    private static final Neighbour FILTER = new Neighbour();
    // pushes onto players, counted for the crowding benchmark's check that players lose none
    private static long playerPushes;

    private CrowdPush() {
    }

    /** Pushable entities other than the one asking; set up once per search. */
    private static final class Neighbour implements Predicate<Entity> {
        Entity self;
        Predicate<Entity> pushable;

        @Override
        public boolean test(Entity other) {
            return other != self && pushable.test(other);
        }
    }

    /** From onInitialize: lets go of the last crowd when a server stops, so no world outlives it. */
    public static void register() {
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> NEIGHBOURS.clear());
    }

    /** How many pushes onto players the cramming step has made; read on the server thread. */
    public static long playerPushes() {
        return playerPushes;
    }

    /** The current cap; 0 means vanilla. */
    public static int limit() {
        return limit;
    }

    /** For the crowding benchmark: compares vanilla (0) against the cap within one run. */
    public static void setLimit(int value) {
        limit = Math.max(0, value);
    }

    /** True when this entity's cramming step is shortened: a mob on the server with the cap on. */
    public static boolean applies(LivingEntity self) {
        return limit > 0 && !(self instanceof PlayerEntity) && self.getEntityWorld() instanceof ServerWorld;
    }

    /** The neighbour list for the cramming step: vanilla's, or the shortened one described above. */
    public static List<Entity> crammed(World world, LivingEntity self, Box box, Operation<List<Entity>> vanilla) {
        if (!applies(self) || !(world instanceof ServerWorld server)) return vanilla.call(world, self, box);
        int gamerule = server.getGameRules().getValue(GameRules.MAX_ENTITY_CRAMMING);
        int cap = Math.max(gamerule + 1, limit);
        List<Entity> list = NEIGHBOURS;
        list.clear();
        FILTER.self = self;
        FILTER.pushable = EntityPredicates.canBePushedBy(self);
        world.collectEntitiesByType(ANY, box, FILTER, list, cap);
        boolean fallback = false;
        if (list.size() >= cap) {
            fallback = undecided(list, gamerule);
            if (!fallback) addPlayers(world, box, list);
        }
        FILTER.self = null;
        FILTER.pushable = null;
        if (fallback) {
            list.clear();
            return vanilla.call(world, self, box);
        }
        if (list.size() > 1) Collections.rotate(list, -Math.floorMod(self.age + self.getId(), list.size()));
        return list;
    }

    /** One push in the cramming step: always onto players, otherwise only while this tick's count is under the cap. */
    public static void push(LivingEntity self, Entity other, LocalIntRef pushed, Operation<Void> vanilla) {
        if (other instanceof PlayerEntity) {
            playerPushes++;
            vanilla.call(self, other);
        } else if (!applies(self)) {
            vanilla.call(self, other);
        } else if (pushed.get() < limit) {
            pushed.set(pushed.get() + 1);
            vanilla.call(self, other);
        }
    }

    // a shortened list with riders in it and no more non-riders than the gamerule can't settle the damage rule
    private static boolean undecided(List<Entity> list, int gamerule) {
        if (gamerule <= 0) return false;
        int riders = 0;
        for (Entity e : list) if (e.hasVehicle()) riders++;
        return riders > 0 && list.size() - riders <= gamerule;
    }

    private static void addPlayers(World world, Box box, List<Entity> list) {
        for (PlayerEntity player : world.getPlayers()) {
            if (player.getBoundingBox().intersects(box) && FILTER.test(player) && !list.contains(player)) list.add(player);
        }
    }
}
