package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.passive.PigEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.screen.HorseScreenHandler;
import net.minecraft.storage.NbtReadView;
import net.minecraft.storage.NbtWriteView;
import net.minecraft.test.TestContext;
import net.minecraft.util.ErrorReporter;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.wildlife.animals.GreatStoutsnoutEntity;
import net.sevenstars.middleearth.features.wildlife.animals.StoutsnoutEntity;
import net.sevenstars.middleearth.features.wildlife.animals.StoutsnoutTrim;
import net.sevenstars.middleearth.features.wildlife.animals.Stoutsnouts;
import net.sevenstars.middleearth.features.wildlife.animals.TruffleGround;
import net.sevenstars.middleearth.features.wildlife.saddlebags.SaddlebagSlot;
import net.sevenstars.middleearth.features.wildlife.saddlebags.Saddlebags;
import net.sevenstars.middleearth.item.ResourceItemsME;
import net.sevenstars.middleearth.resources.persistent_datas.PlayerDataService;

// Stoutsnouts answer to Dwarves only, wear trims that shears take off before the saddle, and carry saddlebags;
// a Great Stoutsnout keeps its own stats, and a chunk's truffles run out.
public class StoutsnoutTests {
    // the seat in Stoutsnouts, and how far below its seat vanilla puts a seated player's feet
    private static final double SADDLED_SEAT = 1.21, RIDER_BELOW_SEAT = 0.6, SADDLED_FEET = SADDLED_SEAT - RIDER_BELOW_SEAT;
    private static StoutsnoutEntity boar(TestContext context, boolean tame) {
        StoutsnoutEntity boar = context.spawnEntity(Stoutsnouts.STOUTSNOUT_BOAR, new BlockPos(1, 1, 1));
        boar.setTame(tame);
        return boar;
    }

    private static PlayerEntity player(TestContext context, String race, Item held) {
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        context.assertTrue(PlayerDataService.setRace(player, context.getWorld(), MiddleEarth.id(race)), "no race " + race);
        player.setStackInHand(Hand.MAIN_HAND, new ItemStack(held, held.getMaxCount()));
        return player;
    }

    @GameTest
    public void onlyDwarvesFeedAWildStoutsnout(TestContext context) {
        StoutsnoutEntity wild = boar(context, false);
        PlayerEntity man = player(context, "human", Items.CARROT);
        wild.interactMob(man, Hand.MAIN_HAND);
        context.assertTrue(man.getMainHandStack().getCount() == Items.CARROT.getMaxCount() && !wild.isTame(), "a Man fed or tamed a Stoutsnout");
        PlayerEntity dwarf = player(context, "dwarf", Items.CARROT);
        wild.interactMob(dwarf, Hand.MAIN_HAND);
        context.assertTrue(dwarf.getMainHandStack().getCount() == Items.CARROT.getMaxCount() - 1, "a Dwarf could not feed a wild Stoutsnout");
        context.complete();
    }

    @GameTest
    public void trimsFitFromTheirMaterial(TestContext context) {
        StoutsnoutEntity tame = boar(context, true);
        PlayerEntity dwarf = player(context, "dwarf", ResourceItemsME.KHAZAD_STEEL_INGOT);
        tame.interactMob(dwarf, Hand.MAIN_HAND);
        context.assertTrue(tame.getTrim() == StoutsnoutTrim.KHAZAD_STEEL, "khazad steel did not fit a trim, got " + tame.getTrim());
        context.assertTrue(dwarf.getMainHandStack().getCount() == ResourceItemsME.KHAZAD_STEEL_INGOT.getMaxCount() - 1, "the ingot was not used up");
        PlayerEntity man = player(context, "human", Items.GOLD_NUGGET);
        tame.interactMob(man, Hand.MAIN_HAND);
        context.assertTrue(tame.getTrim() == StoutsnoutTrim.KHAZAD_STEEL, "a Man changed the trim");
        context.complete();
    }

    @GameTest
    public void shearsTakeTheTrimBeforeTheSaddle(TestContext context) {
        StoutsnoutEntity tame = boar(context, true);
        tame.setTrim(StoutsnoutTrim.GOLD);
        tame.equipStack(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
        PlayerEntity dwarf = player(context, "dwarf", Items.SHEARS);
        tame.interact(dwarf, Hand.MAIN_HAND);
        context.assertTrue(tame.getTrim() == StoutsnoutTrim.NONE, "shears left the trim on");
        context.assertFalse(tame.getEquippedStack(EquipmentSlot.SADDLE).isEmpty(), "shears took the saddle along with the trim");
        context.complete();
    }

    @GameTest
    public void stoutsnoutsCarrySaddlebags(TestContext context) {
        StoutsnoutEntity tame = boar(context, true);
        tame.equipStack(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
        context.assertTrue(Saddlebags.fit(tame, new ItemStack(Saddlebags.SADDLEBAGS)), "bags did not go on a saddled Stoutsnout");
        PlayerEntity dwarf = player(context, "dwarf", Items.STICK);
        HorseScreenHandler handler = new HorseScreenHandler(1, dwarf.getInventory(), new SimpleInventory(0), tame, 0);
        context.assertTrue(handler.slots.getLast() instanceof SaddlebagSlot, "no bag slot on the Stoutsnout's screen");
        context.complete();
    }

    @GameTest
    public void breedsOnRootsWithItsOwnKind(TestContext context) {
        StoutsnoutEntity tame = boar(context, true);
        context.assertTrue(tame.isBreedingItem(new ItemStack(Items.CARROT)) && tame.isBreedingItem(new ItemStack(Items.POTATO)), "carrots or potatoes refused");
        context.assertFalse(tame.isBreedingItem(new ItemStack(Items.WHEAT)), "wheat accepted");
        PigEntity pig = context.spawnEntity(EntityType.PIG, new BlockPos(2, 1, 1));
        context.assertFalse(tame.canBreedWith(pig), "bred with a pig");
        context.complete();
    }

    @GameTest
    public void aGreatStoutsnoutKeepsItsStatsThroughASave(TestContext context) {
        GreatStoutsnoutEntity great = context.spawnEntity(Stoutsnouts.GREAT_STOUTSNOUT, new BlockPos(1, 1, 1));
        double health = great.getAttributeBaseValue(EntityAttributes.MAX_HEALTH);
        context.assertTrue(health >= 44 && health <= 52, "a Great Stoutsnout spawned with " + health + " health");
        great.setForaging(true);
        NbtWriteView view = NbtWriteView.create(ErrorReporter.EMPTY, context.getWorld().getRegistryManager());
        great.writeData(view);
        GreatStoutsnoutEntity loaded = Stoutsnouts.GREAT_STOUTSNOUT.create(context.getWorld(), SpawnReason.LOAD);
        context.assertTrue(loaded != null, "no Great Stoutsnout to load into");
        loaded.readData(NbtReadView.create(ErrorReporter.EMPTY, context.getWorld().getRegistryManager(), view.getNbt()));
        context.assertEquals(health, loaded.getAttributeBaseValue(EntityAttributes.MAX_HEALTH), "health after loading");
        context.assertTrue(loaded.isForaging(), "foraging was not saved");
        context.complete();
    }

    @GameTest
    public void onlyDwarvesRideAGreatStoutsnout(TestContext context) {
        GreatStoutsnoutEntity great = context.spawnEntity(Stoutsnouts.GREAT_STOUTSNOUT, new BlockPos(1, 1, 1));
        context.assertTrue(great.mayHandle(player(context, "dwarf", Items.STICK)), "a Dwarf may not ride a Great Stoutsnout");
        context.assertFalse(great.mayHandle(player(context, "human", Items.STICK)), "a Man may ride a Great Stoutsnout");
        context.complete();
    }

    @GameTest
    public void theOwnerSneakingWithAStickSetsItToForage(TestContext context) {
        StoutsnoutEntity tame = boar(context, true);
        PlayerEntity dwarf = player(context, "dwarf", Items.STICK);
        // A mock player isn't a server player, which the player overload needs before it sets an owner
        tame.tameBeast((LivingEntity) dwarf);
        dwarf.setSneaking(true);
        tame.interactMob(dwarf, Hand.MAIN_HAND);
        context.assertTrue(tame.isForaging() && !tame.isSitting(), "sneaking with a stick did not set it to forage");
        tame.interactMob(dwarf, Hand.MAIN_HAND);
        context.assertFalse(tame.isForaging(), "a second time did not call it back");
        context.complete();
    }

    @GameTest
    public void greatParentsMostlyBreedGreatYoung(TestContext context) {
        GreatStoutsnoutEntity sire = context.spawnEntity(Stoutsnouts.GREAT_STOUTSNOUT, new BlockPos(1, 1, 1));
        GreatStoutsnoutEntity dam = context.spawnEntity(Stoutsnouts.GREAT_STOUTSNOUT, new BlockPos(3, 1, 1));
        int greats = 0;
        for (int i = 0; i < 100; i++) {
            if (!(sire.createChild(context.getWorld(), dam) instanceof StoutsnoutEntity child)) continue;
            if (child instanceof GreatStoutsnoutEntity) {
                greats++;
                double health = child.getAttributeBaseValue(EntityAttributes.MAX_HEALTH);
                context.assertTrue(health >= 44 && health <= 52, "a Great young one has " + health + " health");
            }
            child.discard();
        }
        context.assertTrue(greats >= 40 && greats <= 80, greats + " of 100 young of two Great parents were Great, expected about 60");
        context.complete();
    }

    @GameTest
    public void aChunkGivesNoTrufflesAfterFourFinds(TestContext context) {
        BlockPos ground = context.getAbsolutePos(new BlockPos(1, 0, 1));
        for (int find = 0; find < TruffleGround.FINDS_PER_CHUNK; find++) {
            context.assertFalse(TruffleGround.depleted(context.getWorld(), ground), "depleted after " + find + " finds");
            TruffleGround.recordFind(context.getWorld(), ground);
        }
        context.assertTrue(TruffleGround.depleted(context.getWorld(), ground), "four finds did not deplete the chunk");
        context.getWorld().getWorldChunk(ground).removeAttached(TruffleGround.DIGS);
        context.complete();
    }

    @GameTest
    public void noTrufflesOutsideTheTruffleBiomes(TestContext context) {
        context.setBlockState(new BlockPos(1, 0, 1), Blocks.GRASS_BLOCK);
        context.setBlockState(new BlockPos(3, 1, 1), Blocks.SPRUCE_LOG);
        BlockPos ground = context.getAbsolutePos(new BlockPos(1, 0, 1));
        context.assertFalse(context.getWorld().getBiome(ground).isIn(TruffleGround.BIOMES), "the test ground lies in a truffle biome");
        context.assertFalse(TruffleGround.isGround(context.getWorld(), ground), "truffle ground outside the truffle biomes");
        context.complete();
    }

    @GameTest
    public void aRiddenGreatStoutsnoutPassesAThreeHighDoor(TestContext context) {
        for (int y = 1; y <= 3; y++) {
            context.setBlockState(new BlockPos(3, y, 0), Blocks.STONE);
            context.setBlockState(new BlockPos(3, y, 3), Blocks.STONE);
        }
        context.setBlockState(new BlockPos(3, 4, 1), Blocks.STONE);
        context.setBlockState(new BlockPos(3, 4, 2), Blocks.STONE);
        GreatStoutsnoutEntity great = context.spawnEntity(Stoutsnouts.GREAT_STOUTSNOUT, new BlockPos(1, 1, 2));
        great.setTame(true);
        PlayerEntity dwarf = player(context, "dwarf", Items.STICK);
        context.assertTrue(dwarf.startRiding(great), "a Dwarf could not mount the Great Stoutsnout");
        for (double x = 1.5; x <= 5.5; x += 0.1) {
            Vec3d at = context.getAbsolute(new Vec3d(x, 1, 2));
            great.refreshPositionAndAngles(at.x, at.y, at.z, -90.0F, 0.0F);
            great.updatePassengerPosition(dwarf);
            context.assertTrue(context.getWorld().isSpaceEmpty(great), "the Great Stoutsnout hits the doorway at x " + x);
            context.assertTrue(context.getWorld().isSpaceEmpty(dwarf), "its rider hits the lintel at x " + x);
            context.assertFalse(dwarf.isInsideWall(), "its rider's eyes are in the lintel at x " + x);
        }
        context.complete();
    }

    @GameTest
    public void aRiderSitsOnTheSaddleOfEitherSize(TestContext context) {
        StoutsnoutEntity common = boar(context, true);
        GreatStoutsnoutEntity great = context.spawnEntity(Stoutsnouts.GREAT_STOUTSNOUT, new BlockPos(4, 1, 4));
        great.setTame(true);
        PlayerEntity first = player(context, "dwarf", Items.STICK), second = player(context, "dwarf", Items.STICK);
        context.assertTrue(first.startRiding(common) && second.startRiding(great), "a Dwarf could not mount");
        common.updatePassengerPosition(first);
        great.updatePassengerPosition(second);
        context.assertTrue(Math.abs(first.getY() - common.getY() - SADDLED_FEET) < 0.001,
            "a rider's feet sit " + (first.getY() - common.getY()) + " above a Stoutsnout's, expected " + SADDLED_FEET);
        double greatFeet = SADDLED_SEAT * Stoutsnouts.GREAT_SCALE - RIDER_BELOW_SEAT;
        context.assertTrue(Math.abs(second.getY() - great.getY() - greatFeet) < 0.001,
            "a rider's feet sit " + (second.getY() - great.getY()) + " above a Great Stoutsnout's, expected " + greatFeet);
        context.complete();
    }
}
