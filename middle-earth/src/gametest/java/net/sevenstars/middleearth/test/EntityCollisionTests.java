package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.Entity;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.MovementType;
import net.minecraft.entity.mob.MobEntity;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.entity.vehicle.BoatEntity;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3d;
import net.sevenstars.middleearth.perf.CollidableEntities;

/**
 * Entity collisions with the collision search skipped where it can find nothing: boats and minecarts still bump into
 * the mobs, players and boats in their way, as in vanilla, and an item inside a boat still finds its space taken.
 */
public class EntityCollisionTests {
    // how far a vehicle is asked to move into the entity in front of it
    private static final double PUSH = 3.0;

    @GameTest
    public void aBoatIsBlockedByACow(TestContext context) {
        floor(context);
        Entity boat = context.spawnEntity(EntityType.OAK_BOAT, new Vec3d(1.5, 1, 3.5));
        MobEntity cow = context.spawnEntity(EntityType.COW, new Vec3d(3.5, 1, 3.5));
        cow.setAiDisabled(true);
        assertBlocked(context, boat, cow);
    }

    @GameTest
    public void aMinecartIsBlockedByAPlayer(TestContext context) {
        floor(context);
        Entity cart = context.spawnEntity(EntityType.MINECART, new Vec3d(1.5, 1, 3.5));
        // a player in the world, so the search can find it
        ServerPlayerEntity player = context.createMockCreativeServerPlayerInWorld();
        player.refreshPositionAndAngles(context.getAbsolute(new Vec3d(3.5, 1, 3.5)), 0, 0);
        try {
            assertBlocked(context, cart, player);
        } finally {
            MockPlayers.logOut(context, player);
        }
    }

    @GameTest
    public void aBoatIsBlockedByAnotherBoat(TestContext context) {
        floor(context);
        Entity boat = context.spawnEntity(EntityType.OAK_BOAT, new Vec3d(1.5, 1, 3.5));
        Entity other = context.spawnEntity(EntityType.OAK_BOAT, new Vec3d(4.5, 1, 3.5));
        assertBlocked(context, boat, other);
    }

    @GameTest
    public void anItemInsideABoatFindsItsSpaceTaken(TestContext context) {
        floor(context);
        Vec3d at = new Vec3d(3.5, 1, 3.5);
        ItemEntity item = context.spawnItem(Items.STICK, at);
        Box space = item.getBoundingBox().contract(1.0E-7);
        context.assertTrue(context.getWorld().isSpaceEmpty(item, space), "the item's space is taken before any boat is there");
        Entity boat = context.spawnEntity(EntityType.OAK_BOAT, at);
        context.assertTrue(boat.getBoundingBox().intersects(space), "the boat doesn't overlap the item");
        context.assertFalse(context.getWorld().isSpaceEmpty(item, space), "the item's space counts as empty with a boat in it");
        context.complete();
    }

    // the override checks find the two methods by their run-time names, and answer as the classes really are; a wrong
    // name fails here in development too, rather than quietly counting every class as overridden
    @GameTest
    public void theOverrideChecksFindTheirMethods(TestContext context) {
        for (String name : new String[] {CollidableEntities.IS_COLLIDABLE, CollidableEntities.COLLIDES_WITH}) {
            try {
                Entity.class.getMethod(name, Entity.class);
            } catch (NoSuchMethodException e) {
                context.assertTrue(false, "Entity has no method " + name + ", so every entity counts as overriding it");
            }
        }
        context.assertFalse(CollidableEntities.tracked(CowEntity.class), "a cow is tracked as collidable");
        context.assertTrue(CollidableEntities.tracked(BoatEntity.class), "a boat isn't tracked as collidable");
        context.assertFalse(CollidableEntities.choosesOwnCollisions(CowEntity.class), "a cow counts as choosing its own collisions");
        context.assertTrue(CollidableEntities.choosesOwnCollisions(BoatEntity.class), "a boat doesn't count as choosing its own collisions");
        context.complete();
    }

    // moves the vehicle towards the obstacle and checks it stops at the obstacle's side rather than passing into it
    private static void assertBlocked(TestContext context, Entity vehicle, Entity obstacle) {
        context.assertTrue(CollidableEntities.ENABLED, "the collision skip is off, so this test checks nothing");
        double start = vehicle.getX();
        vehicle.move(MovementType.SELF, new Vec3d(PUSH, 0, 0));
        double front = vehicle.getBoundingBox().maxX, back = obstacle.getBoundingBox().minX;
        context.assertTrue(vehicle.getX() > start, "the " + name(vehicle) + " didn't move at all");
        context.assertTrue(front <= back + 1.0E-6, "the " + name(vehicle) + " passed into the " + name(obstacle)
                + " (front " + front + ", obstacle starts at " + back + ")");
        context.complete();
    }

    private static String name(Entity entity) {
        return entity.getType().getName().getString().toLowerCase(java.util.Locale.ROOT);
    }

    private static void floor(TestContext context) {
        for (int x = 0; x < 8; x++) for (int z = 0; z < 8; z++) context.setBlockState(x, 0, z, Blocks.STONE);
    }
}
