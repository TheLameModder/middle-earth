package net.sevenstars.middleearth.perf;

import it.unimi.dsi.fastutil.objects.ReferenceOpenHashSet;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Box;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.world.World;

import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Entities ask the world for other entities they can't pass through, both when they move and when they check that the
 * space they stand in is empty. For most entities only classes that override isCollidable (boats, minecarts, shulkers
 * and the like) can answer yes, and there are few of them, so the server keeps those in a set and skips the search
 * when none is near. Entities that override collidesWith (boats and minecarts, which also bump into anything pushable)
 * always search, as does a search made with no entity. The two overrides are looked up by their names at run time
 * (mapped from intermediary, so the check works in a released jar as well as in development); a name that can't be
 * found counts as overridden, so the search always runs. -Dmiddleearth.collidableSet=false asks the world every time.
 */
public final class CollidableEntities {
    public static final boolean ENABLED = PerfSettings.flag("collidableSet", true);
    /** Entity.isCollidable(Entity) and Entity.collidesWith(Entity) under their names at run time. */
    public static final String IS_COLLIDABLE = runtimeName("method_30948"), COLLIDES_WITH = runtimeName("method_30949");
    private static final Logger LOG = LoggerFactory.getLogger("middle-earth/collidable-entities");
    private static volatile boolean reportedMissing;
    private static final Set<Entity> TRACKED = new ReferenceOpenHashSet<>();
    private static final ClassValue<Boolean> CAN_COLLIDE = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod(IS_COLLIDABLE, Entity.class).getDeclaringClass() != Entity.class;
            } catch (NoSuchMethodException e) {
                reportMissing(IS_COLLIDABLE);
                return true;
            }
        }
    };

    // classes that choose for themselves what they collide with, so the tracked set can't answer for them
    private static final ClassValue<Boolean> OWN_RULES = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                return type.getMethod(COLLIDES_WITH, Entity.class).getDeclaringClass() != Entity.class;
            } catch (NoSuchMethodException e) {
                reportMissing(COLLIDES_WITH);
                return true;
            }
        }
    };

    static {
        LOG.info("Collision checks look up isCollidable as {} and collidesWith as {}", IS_COLLIDABLE, COLLIDES_WITH);
    }

    private CollidableEntities() {
    }

    /** True when entities of this class are kept in the tracked set: they override isCollidable. */
    public static boolean tracked(Class<? extends Entity> type) {
        return CAN_COLLIDE.get(type);
    }

    /** True when entities of this class always search: they override collidesWith. */
    public static boolean choosesOwnCollisions(Class<? extends Entity> type) {
        return OWN_RULES.get(type);
    }

    private static String runtimeName(String intermediary) {
        return FabricLoader.getInstance().getMappingResolver().mapMethodName("intermediary", "net.minecraft.class_1297", intermediary,
                "(Lnet/minecraft/class_1297;)Z");
    }

    private static void reportMissing(String name) {
        if (reportedMissing) return;
        reportedMissing = true;
        LOG.warn("Entity has no method {}; every entity will search for collisions as in vanilla", name);
    }

    public static void track(Entity entity) {
        if (CAN_COLLIDE.get(entity.getClass())) TRACKED.add(entity);
    }

    public static void untrack(Entity entity) {
        TRACKED.remove(entity);
    }

    /** True when the world's search for entities that self collides with in this box is sure to find none. */
    public static boolean noneToFind(World world, Entity self, Box box) {
        return ENABLED && world instanceof ServerWorld && self != null && !OWN_RULES.get(self.getClass()) && !anyNear(world, self, box);
    }

    /** False only when no tracked collidable in this world touches the box, so the world search would find nothing. */
    public static boolean anyNear(World world, Entity self, Box box) {
        if (TRACKED.isEmpty()) return false;
        Box grown = box.expand(1.0E-7);
        for (Entity other : TRACKED) {
            if (other != self && other.getEntityWorld() == world && other.getBoundingBox().intersects(grown)) return true;
        }
        return false;
    }
}
