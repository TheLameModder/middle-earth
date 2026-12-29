package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.block.LeveledCauldronBlock;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Hand;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.cooking.brew.BrewBlocks;
import net.sevenstars.middleearth.features.cooking.brew.BrewContents;
import net.sevenstars.middleearth.features.cooking.brew.BrewItems;
import net.sevenstars.middleearth.features.cooking.brew.KegBlockEntity;
import net.sevenstars.middleearth.features.cooking.herb.DryingRackBlockEntity;
import net.sevenstars.middleearth.features.cooking.herb.HerbBlocks;
import net.sevenstars.middleearth.features.smithing.SmithingBlocks;
import net.sevenstars.middleearth.features.smithing.SmithingItems;
import net.sevenstars.middleearth.features.smithing.block.crucible.CrucibleVesselBlockEntity;
import net.sevenstars.middleearth.features.smithing.block.shapingAnvil.ShapingAnvilBlockEntity;
import net.sevenstars.middleearth.features.smithing.item.CrucibleLoad;
import net.sevenstars.middleearth.features.smithing.item.CruciblePour;
import net.sevenstars.middleearth.features.smithing.item.CrucibleTongsItem;
import net.sevenstars.middleearth.features.smithing.item.PourTarget;
import net.sevenstars.middleearth.features.smithing.item.TemperatureDataComponent;
import net.sevenstars.middleearth.features.smithing.tongs.TongsWork;
import net.sevenstars.middleearth.item.DataComponentTypesME;
import net.sevenstars.middleearth.item.ToolItemsME;
import net.sevenstars.middleearth.item.items.rings.RefineryTongsItem;

import java.util.List;
import java.util.Optional;

/**
 * The stations' shared entry points, driven by a creature that is no player (an armor stand holding the tools): tongs
 * set a hot piece on an anvil, lift it back and quench it, wearing once a move; a hammer blow wears the hammer; a
 * piece held in a creature's tongs cools on the players' curve; a keg takes a base, refuses a draw while fermenting and
 * is signed with a plain name; a drying rack hangs and gives back a bunch; a creature's crucible tongs pour into a
 * standing crucible, the pour running on as the tongs tick in its hand.
 */
public class StationEntryTests {
    private static final BlockPos AT = new BlockPos(2, 1, 2);
    // a forge-hot piece, and a nearly cold one that loses at least a degree every second
    private static final int HOT = 100, WARM = 10;
    // one ingot of metal, in millibuckets
    private static final int INGOT = 144;

    @GameTest
    public void tongsMoveAHotPieceAndQuenchIt(TestContext context) {
        ServerWorld world = context.getWorld();
        context.setBlockState(AT, SmithingBlocks.ELVEN_TREATED_ANVIL);
        BlockPos water = AT.east(2);
        context.setBlockState(water, Blocks.WATER_CAULDRON.getDefaultState().with(LeveledCauldronBlock.LEVEL, 3));
        // copper tongs, which wear; steel tongs never do
        ArmorStandEntity smith = holding(context, new ItemStack(ToolItemsME.COPPER_SMITHING_TONGS));
        ItemStack tongs = smith.getMainHandStack();
        RefineryTongsItem.hold(tongs, hot(Items.IRON_INGOT));
        ShapingAnvilBlockEntity anvil = context.getBlockEntity(AT, ShapingAnvilBlockEntity.class);

        context.assertEquals(TongsWork.Result.DONE, TongsWork.toAnvil(world, anvil, smith, tongs), "the piece goes on the anvil");
        context.assertTrue(anvil.getStack(0).isOf(Items.IRON_INGOT) && RefineryTongsItem.held(tongs).isEmpty(), "the tongs let go of it");
        context.assertEquals(TongsWork.Result.DONE, TongsWork.fromAnvil(world, anvil, smith, tongs), "the tongs lift it back");
        context.assertTrue(anvil.getStack(0).isEmpty(), "the anvil is clear");

        ItemStack cooled = TongsWork.quench(world, context.getAbsolutePos(water), smith, tongs);
        context.assertTrue(cooled.isOf(Items.IRON_INGOT) && !RefineryTongsItem.isHot(cooled), "the quenched piece comes back cold");
        context.assertTrue(RefineryTongsItem.held(tongs).isEmpty(), "the tongs are empty after the quench");
        context.expectBlockProperty(water, LeveledCauldronBlock.LEVEL, 2);
        context.assertEquals(3, tongs.getDamage(), "each move wears the tongs once");
        context.assertTrue(TongsWork.quench(world, context.getAbsolutePos(water), smith, tongs).isEmpty(), "empty tongs quench nothing");
        context.complete();
    }

    @GameTest
    public void aBlowFromAnyStrikerWearsTheHammer(TestContext context) {
        context.setBlockState(AT, SmithingBlocks.ELVEN_TREATED_ANVIL);
        ShapingAnvilBlockEntity anvil = context.getBlockEntity(AT, ShapingAnvilBlockEntity.class);
        anvil.setStack(0, hot(Items.IRON_INGOT));
        ArmorStandEntity smith = holding(context, new ItemStack(item("dwarven_smithing_hammer")));
        ItemStack hammer = smith.getMainHandStack();
        anvil.strikeAs(context.getWorld(), smith, hammer);
        context.assertEquals(1, hammer.getDamage(), "the blow wears the hammer by one");
        context.assertTrue(anvil.striker == null, "no striker is left behind");
        context.complete();
    }

    @GameTest(maxTicks = 80)
    public void aPieceInACreaturesTongsCools(TestContext context) {
        ItemStack tongs = new ItemStack(ToolItemsME.STEEL_SMITHING_TONGS);
        RefineryTongsItem.hold(tongs, heated(Items.IRON_INGOT, WARM));
        ArmorStandEntity smith = holding(context, tongs);
        context.runAtTick(60, () -> {
            int left = RefineryTongsItem.temperature(RefineryTongsItem.held(smith.getMainHandStack()));
            context.assertTrue(left < WARM, "the held piece has cooled, now " + left);
            context.complete();
        });
    }

    @GameTest
    public void aKegTakesABaseAndIsSignedByName(TestContext context) {
        context.setBlockState(AT, BrewBlocks.KEG);
        KegBlockEntity keg = context.getBlockEntity(AT, KegBlockEntity.class);
        ItemStack bases = new ItemStack(BrewItems.BASE_BOTTLE, 2);
        bases.set(DataComponentTypesME.BREW, BrewContents.base(MiddleEarth.id("ale")));
        context.assertTrue(KegBlockEntity.isBase(bases), "an ale base pours");
        context.assertTrue(KegBlockEntity.emptied(bases).isOf(Items.GLASS_BOTTLE), "a bottle is left once poured");
        context.assertTrue(keg.pour(bases) == null, "the base goes in");
        context.assertEquals(1, bases.getCount(), "one base is taken");
        context.assertEquals(1, keg.contents().servings(), "one serving is in");
        context.assertEquals("fermenting", keg.drawRefusal(), "nothing is drawn while it ferments");
        context.assertTrue(keg.sign("Borin", "Hall Ale"), "the brew is signed");
        context.assertEquals(Optional.of("Borin"), keg.contents().artisan(), "signed with the plain name");
        context.complete();
    }

    @GameTest
    public void aRackHangsAndGivesBackABunch(TestContext context) {
        context.setBlockState(AT.up(), Blocks.STONE);
        context.setBlockState(AT, HerbBlocks.DRYING_RACK);
        DryingRackBlockEntity rack = context.getBlockEntity(AT, DryingRackBlockEntity.class);
        ItemStack kelp = new ItemStack(Items.KELP, 3);
        context.assertEquals(DryingRackBlockEntity.Hang.HUNG, rack.hang(context.getWorld(), kelp), "kelp hangs");
        context.assertEquals(2, kelp.getCount(), "one is taken");
        context.assertTrue(!rack.ready(0), "fresh kelp is not dry yet");
        ItemStack taken = rack.take(0);
        context.assertTrue(taken.isOf(Items.KELP) && taken.getCount() == 1, "the bunch comes back");
        context.assertTrue(rack.bunch(0).isEmpty(), "the slot is free");
        context.complete();
    }

    @GameTest(maxTicks = CruciblePour.POUR_AT + 30)
    public void aCreaturePoursItsCrucibleIntoAStandingOne(TestContext context) {
        ServerWorld world = context.getWorld();
        for (int x = 0; x < 5; x++) {
            for (int z = 0; z < 5; z++) context.setBlockState(new BlockPos(x, 0, z), Blocks.STONE);
        }
        context.setBlockState(AT, SmithingBlocks.CRUCIBLE);
        // a villager rather than an armor stand: its hands tick their items, as a settlement smith's do
        VillagerEntity smith = context.spawnEntity(EntityType.VILLAGER, AT.south(2));
        smith.setAiDisabled(true);
        ItemStack tongs = new ItemStack(SmithingItems.CRUCIBLE_TONGS);
        CrucibleTongsItem.hold(tongs, new CrucibleLoad(List.of(), INGOT, "iron", 1F, world.getTime()));
        smith.setStackInHand(Hand.MAIN_HAND, tongs);
        ItemStack held = smith.getMainHandStack();

        context.assertTrue(PourTarget.startPour(world, smith, held, context.getAbsolutePos(AT)) == null, "the pour starts");
        context.assertTrue(CrucibleTongsItem.pouring(held), "the tongs are pouring");
        context.runAtTick(CruciblePour.POUR_AT + 10, () -> {
            CrucibleVesselBlockEntity vessel = context.getBlockEntity(AT, CrucibleVesselBlockEntity.class);
            context.assertEquals(INGOT, vessel.load().storage(), "the metal lands in the standing crucible");
            context.assertEquals(0, CrucibleTongsItem.load(held).storage(), "the carried pot is empty");
            context.complete();
        });
    }

    private static ArmorStandEntity holding(TestContext context, ItemStack tool) {
        ArmorStandEntity stand = context.spawnEntity(EntityType.ARMOR_STAND, AT.south(2));
        stand.setStackInHand(Hand.MAIN_HAND, tool);
        return stand;
    }

    private static ItemStack hot(Item item) {
        return heated(item, HOT);
    }

    private static ItemStack heated(Item item, int heat) {
        ItemStack stack = new ItemStack(item);
        stack.set(DataComponentTypesME.TEMPERATURE_DATA, new TemperatureDataComponent(heat));
        return stack;
    }

    private static Item item(String name) {
        return Registries.ITEM.get(MiddleEarth.id(name));
    }
}
