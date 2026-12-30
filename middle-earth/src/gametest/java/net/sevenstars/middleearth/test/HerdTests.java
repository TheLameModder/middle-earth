package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.AnimalEntity;
import net.minecraft.entity.passive.CowEntity;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.features.npcs.routine.RoutineHerds;
import net.sevenstars.middleearth.features.world.placed.PlacedBlocks;
import net.sevenstars.middleearth.features.world.placed.PlacedBy;
import net.sevenstars.middleearth.features.world.settlement.HerdBook;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;

/** Wild herds: which animals and grounds the daily census counts, and how many young a herd may have. */
public class HerdTests {
    private static final Identifier COW = Registries.ENTITY_TYPE.getId(EntityType.COW);
    private static final DoubleSupplier ALWAYS = () -> 0.0;
    private static final long DAY = 100;
    private static final int ADULTS = 4;
    private static final int PEAK = 6;
    private static final int CAPACITY = 10;
    // Far past any chunk a test server keeps loaded
    private static final int FAR = 100_000;

    @GameTest
    public void onlyFreeAnimalsAreCounted(TestContext context) {
        ServerWorld world = context.getWorld();
        CowEntity free = context.spawnEntity(EntityType.COW, new BlockPos(1, 2, 1));
        CowEntity named = context.spawnEntity(EntityType.COW, new BlockPos(1, 2, 5));
        named.setCustomName(Text.literal("Bess"));
        for(int x = 4; x <= 6; x++)
            for(int z = 4; z <= 6; z++)
                if(x != 5 || z != 5)
                    context.setBlockState(new BlockPos(x, 2, z), Blocks.OAK_FENCE);
        CowEntity penned = context.spawnEntity(EntityType.COW, new BlockPos(5, 2, 5));
        context.setBlockState(new BlockPos(6, 1, 0), Blocks.OAK_PLANKS);
        PlacedBlocks.mark(world, context.getAbsolutePos(new BlockPos(6, 1, 0)), PlacedBy.PLAYER);
        CowEntity byBuild = context.spawnEntity(EntityType.COW, new BlockPos(6, 2, 0));
        context.assertTrue(RoutineHerds.isWild(world, null, free), "a cow roaming free is wild");
        context.assertFalse(RoutineHerds.isWild(world, null, named), "a named cow is someone's");
        context.assertFalse(RoutineHerds.isWild(world, null, penned), "a penned cow is kept");
        context.assertFalse(RoutineHerds.isWild(world, null, byBuild), "a cow by a player's building is kept");
        context.complete();
    }

    @GameTest
    public void aGroundPastTheLoadedChunksIsLeftUncounted(TestContext context) {
        BlockPos far = context.getAbsolutePos(new BlockPos(FAR, 2, FAR));
        context.assertFalse(RoutineHerds.isCountable(context.getWorld(), far), "a ground whose reach isn't loaded keeps its estimate");
        context.complete();
    }

    @GameTest
    public void aNewGroundTakesItsCapacityFromItsBiome(TestContext context) {
        BlockPos ground = context.getAbsolutePos(new BlockPos(4, 2, 4));
        HerdBook book = new HerdBook();
        RoutineHerds.countGrounds(context.getWorld(), book, Map.of(ground, List.of()), DAY, ALWAYS);
        context.assertTrue(book.hasCapacity(ground), "the first count reads the ground's capacity");
        context.complete();
    }

    @GameTest
    public void oneYoungADayUpToThePeak(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos ground = context.getAbsolutePos(new BlockPos(4, 2, 4));
        for(int i = 0; i < ADULTS; i++)
            context.spawnEntity(EntityType.COW, new BlockPos(1 + i, 2, 2));
        HerdBook book = new HerdBook();
        book.setCapacity(ground, CAPACITY);
        book.put(ground, COW, new HerdBook.Herd(ADULTS, PEAK, DAY - 1, 0, DAY - 1));
        RoutineHerds.countGrounds(world, book, Map.of(ground, cows(context)), DAY, ALWAYS);
        RoutineHerds.countGrounds(world, book, Map.of(ground, cows(context)), DAY, ALWAYS);
        context.runAtTick(1, () -> {
            context.assertEquals(1, calves(context), "one young on the first day, however often the ground is counted");
            RoutineHerds.countGrounds(world, book, Map.of(ground, cows(context)), DAY + 1, ALWAYS);
        });
        context.runAtTick(2, () -> {
            context.assertEquals(2, calves(context), "another the next day");
            RoutineHerds.countGrounds(world, book, Map.of(ground, cows(context)), DAY + 2, ALWAYS);
        });
        context.runAtTick(3, () -> {
            context.assertEquals(2, calves(context), "none once adults and young reach the peak");
            context.complete();
        });
    }

    private static List<AnimalEntity> cows(TestContext context) {
        return new ArrayList<>(context.getEntities(EntityType.COW));
    }

    private static int calves(TestContext context) {
        int calves = 0;
        for(CowEntity cow : context.getEntities(EntityType.COW))
            if(cow.isBaby())
                calves++;
        return calves;
    }
}
