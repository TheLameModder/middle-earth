package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.passive.HorseEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.HorseScreenHandler;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.wildlife.MountRiders;
import net.sevenstars.middleearth.features.wildlife.animals.ShirePonies;
import net.sevenstars.middleearth.features.wildlife.animals.ShirePonyEntity;
import net.sevenstars.middleearth.features.wildlife.saddlebags.SaddlebagSlot;
import net.sevenstars.middleearth.features.wildlife.saddlebags.Saddlebags;
import net.sevenstars.middleearth.resources.datas.common.RaceType;
import net.sevenstars.middleearth.resources.persistent_datas.PlayerDataService;

import java.io.StringReader;
import java.util.List;

// Shire ponies carry Hobbits and Dwarves only, as their mount_riders file says, and are refused cleanly to everyone
// else. They breed only with ponies, foals mostly take a parent's coat, and they carry a chest and saddlebags.
public class ShirePonyTests {
    private static final int FOALS = 100, MIN_PARENT_COATS = 70, LOVE_TICKS = 600;
    private static final double MIN_SPEED = 0.15, MAX_SPEED = 0.24, EPSILON = 1e-6;

    private static ShirePonyEntity pony(TestContext context, BlockPos pos) {
        ShirePonyEntity pony = context.spawnEntity(ShirePonies.SHIRE_PONY, pos);
        pony.setTame(true);
        return pony;
    }

    private static PlayerEntity player(TestContext context, String race) {
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        context.assertTrue(PlayerDataService.setRace(player, context.getWorld(), MiddleEarth.id(race)), "no race " + race);
        return player;
    }

    @GameTest
    public void onlyHobbitsAndDwarvesRidePonies(TestContext context) {
        for (String race : List.of("human", "elf", "hobbit", "dwarf")) {
            ShirePonyEntity pony = pony(context, new BlockPos(1, 1, 1));
            PlayerEntity player = player(context, race);
            boolean fits = race.equals("hobbit") || race.equals("dwarf");
            context.assertTrue(player.startRiding(pony) == fits, race + (fits ? " could not ride" : " rode") + " a pony");
            player.stopRiding();
            pony.discard();
        }
        context.complete();
    }

    // the refusal comes before any rider is added, so no client is ever told of a mount that did not happen
    @GameTest
    public void aRefusedRiderNeverMounts(TestContext context) {
        ShirePonyEntity pony = pony(context, new BlockPos(1, 1, 1));
        pony.equipStack(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
        PlayerEntity man = player(context, "human");
        pony.interact(man, Hand.MAIN_HAND);
        context.runAtTick(2, () -> {
            context.assertFalse(man.hasVehicle(), "a Man is riding the pony");
            context.assertFalse(pony.hasPassengers(), "the pony carries a passenger it refused");
            context.complete();
        });
    }

    @GameTest
    public void ridersComeFromDataWithAFallback(TestContext context) {
        context.assertTrue(MountRiders.racesFor(ShirePonies.SHIRE_PONY, List.of()).containsAll(List.of(RaceType.HOBBIT, RaceType.DWARF)),
            "the pony's mount_riders file was not loaded");
        context.assertTrue(MountRiders.parse(MiddleEarth.id("test"), new StringReader("{\"races\": [\"hobbit\", \"oliphaunt\"]}"))
            .equals(List.of(RaceType.HOBBIT)), "an unknown race was not skipped");
        for (String broken : List.of("{\"races\": [\"oliphaunt\"]}", "{\"races\": []}", "{\"riders\": [\"hobbit\"]}", "{not json", "[]"))
            context.assertTrue(MountRiders.parse(MiddleEarth.id("test"), new StringReader(broken)).isEmpty(), "a broken file gave riders: " + broken);
        context.complete();
    }

    @GameTest
    public void breedsOnlyWithPonies(TestContext context) {
        ShirePonyEntity mare = pony(context, new BlockPos(1, 1, 1));
        ShirePonyEntity stallion = pony(context, new BlockPos(3, 1, 1));
        HorseEntity horse = context.spawnEntity(EntityType.HORSE, new BlockPos(1, 1, 3));
        horse.setTame(true);
        mare.setLoveTicks(LOVE_TICKS);
        stallion.setLoveTicks(LOVE_TICKS);
        horse.setLoveTicks(LOVE_TICKS);
        context.assertTrue(mare.canBreedWith(stallion), "two ponies in love could not breed");
        context.assertFalse(mare.canBreedWith(horse), "a pony bred with a horse");
        context.complete();
    }

    @GameTest
    public void foalsMostlyTakeAParentsCoatAndPonyStats(TestContext context) {
        ServerWorld world = context.getWorld();
        ShirePonyEntity mare = pony(context, new BlockPos(1, 1, 1));
        ShirePonyEntity stallion = pony(context, new BlockPos(3, 1, 1));
        mare.setCoat(ShirePonyEntity.BAY);
        stallion.setCoat(ShirePonyEntity.GREY);
        int parentCoats = 0;
        for (int i = 0; i < FOALS; i++) {
            if (!(mare.createChild(world, stallion) instanceof ShirePonyEntity foal)) throw context.createError("no foal");
            if (foal.getCoat() == ShirePonyEntity.BAY || foal.getCoat() == ShirePonyEntity.GREY) parentCoats++;
            double speed = foal.getAttributeBaseValue(EntityAttributes.MOVEMENT_SPEED);
            context.assertTrue(speed >= MIN_SPEED - EPSILON && speed <= MAX_SPEED + EPSILON, "foal speed outside the pony range: " + speed);
            foal.discard();
        }
        context.assertTrue(parentCoats >= MIN_PARENT_COATS, "only " + parentCoats + " of " + FOALS + " foals took a parent's coat");
        context.complete();
    }

    @GameTest
    public void anyoneCanLoadAChest(TestContext context) {
        ShirePonyEntity pony = pony(context, new BlockPos(1, 1, 1));
        PlayerEntity man = player(context, "human");
        man.setStackInHand(Hand.MAIN_HAND, new ItemStack(Items.CHEST));
        pony.interact(man, Hand.MAIN_HAND);
        context.assertTrue(pony.hasChest(), "a chest did not go on a tame pony");
        context.complete();
    }

    @GameTest
    public void poniesCarrySaddlebags(TestContext context) {
        ShirePonyEntity pony = pony(context, new BlockPos(1, 1, 1));
        pony.equipStack(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
        context.assertTrue(Saddlebags.fit(pony, new ItemStack(Saddlebags.SADDLEBAGS)), "bags did not go on a saddled pony");
        PlayerEntity hobbit = player(context, "hobbit");
        HorseScreenHandler handler = new HorseScreenHandler(1, hobbit.getInventory(), new SimpleInventory(0), pony, 0);
        context.assertTrue(handler.slots.getLast() instanceof SaddlebagSlot, "no bag slot on the pony's screen");
        context.complete();
    }
}
