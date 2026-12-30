package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ChestBlock;
import net.minecraft.block.entity.BarrelBlockEntity;
import net.minecraft.block.entity.ChestBlockEntity;
import net.minecraft.block.enums.ChestType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.loot.LootTables;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.storage.NbtReadView;
import net.minecraft.storage.NbtWriteView;
import net.minecraft.structure.StructurePlacementData;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.Hand;
import net.minecraft.util.ErrorReporter;
import net.minecraft.util.Identifier;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.GameMode;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.entity.EntitiesME;
import net.sevenstars.middleearth.features.npcs.NpcEntity;
import net.sevenstars.middleearth.features.npcs.routine.RoutineStores;
import net.sevenstars.middleearth.features.npcs.routine.SiteStock;
import net.sevenstars.middleearth.features.npcs.routine.StationFuel;
import net.sevenstars.middleearth.features.npcs.routine.StationFuel.Fuel;
import net.sevenstars.middleearth.features.npcs.routine.StoreGoods;
import net.sevenstars.middleearth.features.npcs.routine.StoreView;
import net.sevenstars.middleearth.features.storage.StorageBlocks;
import net.sevenstars.middleearth.features.storage.goods.GoodsBoxBlockEntity;
import net.sevenstars.middleearth.features.world.placed.PlacedBlocks;
import net.sevenstars.middleearth.features.world.placed.PlacedBy;
import net.sevenstars.middleearth.features.world.settlement.SettlementDays;
import net.sevenstars.middleearth.features.world.settlement.SettlementEconomy;
import net.sevenstars.middleearth.features.world.settlement.SettlementRecord;
import net.sevenstars.middleearth.features.world.settlement.SettlementRules;
import net.sevenstars.middleearth.features.world.settlement.SettlementType;
import net.sevenstars.middleearth.features.world.settlement.StoreSync;
import net.sevenstars.middleearth.features.world.structure.StructureStores;
import net.sevenstars.middleearth.registries.content.structurefeatures.StructureFeaturesRegistry;
import net.sevenstars.middleearth.resources.datas.structure_features.StructureFeatureData;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.UnaryOperator;

/**
 * Goods crates and baskets as settlement stores: a crate in a template is guessed as a store meant for what it holds,
 * which an overlay can widen; NPCs and the store sync take from and fill crates by the box's own rules, a player's own
 * crate or chest is never a store, and chests, barrels and loot chests keep working as before through the same view.
 * A smith fires eight orders from one coal or charcoal fetched from a store, never logs or a player's own, and keeps
 * the count through a save; one it can't reach is passed over, and the forge goes on unfired.
 */
public class GoodsBoxStoreTests {
    private static final BlockPos CRATE = new BlockPos(1, 1, 1);
    private static final BlockPos CHEST = new BlockPos(3, 1, 1);
    private static final int STACK = 64, CRATE_COAL = 54 * STACK;
    private static final Identifier COAL = Registries.ITEM.getId(Items.COAL);
    private static final Identifier FUEL = MiddleEarth.id("goods/fuel");
    private static final Identifier FORGE_ROOM = MiddleEarth.id("misty/dwarf_mine/forge");
    private static final BlockPos FORGE_CRATE = new BlockPos(1, 1, 9);
    private static final Identifier ARMS_FORGE = MiddleEarth.id("longbeards/rooms/arms_forge");
    private static final BlockPos ARMS_FORGE_CRATE = new BlockPos(1, 2, 8);

    private static GoodsBoxBlockEntity box(TestContext context, BlockPos at, Block kind, Item item, int count) {
        context.setBlockState(at, kind);
        GoodsBoxBlockEntity box = context.getBlockEntity(at, GoodsBoxBlockEntity.class);
        if (count > 0)
            box.insert(new ItemStack(item), count);
        return box;
    }

    private static StoreView view(TestContext context, BlockPos at, StoreGoods goods) {
        return RoutineStores.storeAt(context.getWorld(), context.getAbsolutePos(at), goods);
    }

    private static StoreGoods meantFor(TestContext context, BlockPos at, Identifier... goods) {
        return new StoreGoods(context.getAbsolutePos(at), List.of(goods), Optional.of(goods[0]));
    }

    private static SettlementRecord settlement(TestContext context, List<StoreGoods> goods, BlockPos... stores) {
        SettlementRecord record = new SettlementRecord(UUID.randomUUID(), Identifier.of("middle-earth", "longbeards_hall"),
                Identifier.of("middle-earth", "longbeards_hall"), "Test", Identifier.of("middle-earth", "longbeards"),
                SettlementType.Kind.SETTLEMENT, 0, new BlockPos(0, 64, 0), Map.of("smith", 1), false);
        List<BlockPos> absolute = new ArrayList<>();
        for (BlockPos store : stores)
            absolute.add(context.getAbsolutePos(store));
        record.setLayout(1, absolute, goods);
        SettlementDays.economyOf(record, SettlementRules.DEFAULT);
        return record;
    }

    private static void placeByHand(TestContext context, BlockPos at, Item item) {
        BlockPos floor = context.getAbsolutePos(at.down());
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        ItemStack stack = new ItemStack(item);
        player.setStackInHand(Hand.MAIN_HAND, stack);
        BlockHitResult hit = new BlockHitResult(Vec3d.ofCenter(floor), Direction.UP, floor, false);
        ((BlockItem) item).place(new ItemPlacementContext(player, Hand.MAIN_HAND, stack, hit));
    }

    @GameTest
    public void aTemplateCrateIsAStoreForWhatItHolds(TestContext context) {
        StructureFeatureData data = StructureFeaturesRegistry.live(context.getWorld().getServer().getStructureTemplateManager(), FORGE_ROOM);
        context.assertTrue(data != null, "the forge room template reads");
        StructureFeatureData.Store crate = data.allStores().stream().filter(store -> store.pos().equals(FORGE_CRATE)).findFirst().orElse(null);
        context.assertTrue(crate != null, "the coal crate is guessed as a store");
        context.assertEquals(List.of(COAL), crate.goods(), "a crate's default goods are what its template holds");
        List<String> skipped = new ArrayList<>();
        StructureStores.Entry fuel = new StructureStores.Entry(FORGE_CRATE, Optional.of(StructureFeatureData.Store.Kind.WORKSHOP),
                List.of(FUEL), Optional.empty(), false);
        List<StructureFeatureData.Store> merged = StructureStores.merge(FORGE_ROOM, List.of(fuel), UnaryOperator.identity(), data.allStores(),
                skipped::add);
        context.assertTrue(skipped.isEmpty(), "an overlay entry on a crate is no longer skipped");
        context.assertEquals(List.of(FUEL), merged.stream().filter(store -> store.pos().equals(FORGE_CRATE)).findFirst().orElseThrow().goods(),
                "the overlay's goods replace the default");
        context.complete();
    }

    @GameTest
    public void anNpcTakesFromACrateAndItsFillDrops(TestContext context) {
        GoodsBoxBlockEntity crate = box(context, CRATE, StorageBlocks.GOODS_CRATE, Items.COAL, CRATE_COAL);
        int stepBefore = ((GoodsBoxBlockEntity.Shown) crate.getRenderData()).step();
        context.assertTrue(RoutineStores.take(context.getWorld(), context.getAbsolutePos(CRATE), Items.COAL, CRATE_COAL / 2), "the coal is taken");
        context.assertEquals(CRATE_COAL / 2, crate.count(), "half the coal is left");
        context.assertTrue(((GoodsBoxBlockEntity.Shown) crate.getRenderData()).step() < stepBefore, "the crate shows less coal");
        context.complete();
    }

    @GameTest
    public void takingPastOneStackIsAllOrNothing(TestContext context) {
        GoodsBoxBlockEntity crate = box(context, CRATE, StorageBlocks.GOODS_CRATE, Items.COAL, 150);
        StoreView view = view(context, CRATE, StoreGoods.none(context.getAbsolutePos(CRATE)));
        context.assertFalse(view.take(Items.COAL, 200), "asking for more than it holds takes nothing");
        context.assertEquals(150, crate.count(), "so all 150 stay");
        context.assertEquals(100, view.takeUpTo(Items.COAL, 100), "100 come out over two stacks");
        context.assertEquals(50, crate.count(), "and 50 stay");
        context.complete();
    }

    @GameTest
    public void aCrateOfIronIsNoSourceOrRoomForCoal(TestContext context) {
        GoodsBoxBlockEntity crate = box(context, CRATE, StorageBlocks.GOODS_CRATE, Items.IRON_INGOT, STACK);
        StoreView view = view(context, CRATE, meantFor(context, CRATE, COAL));
        context.assertEquals(0, view.count(Items.COAL), "no coal in it");
        context.assertFalse(view.take(Items.COAL, 1), "none to take");
        context.assertFalse(view.hasRoomFor(new ItemStack(Items.COAL)), "no room for coal");
        context.assertEquals(0, view.insert(new ItemStack(Items.COAL), 8), "and none goes in");
        context.assertTrue(crate.item() == Items.IRON_INGOT && crate.count() == STACK, "the iron is untouched");
        context.complete();
    }

    @GameTest
    public void theRoomCheckChangesNothing(TestContext context) {
        GoodsBoxBlockEntity empty = box(context, CRATE, StorageBlocks.GOODS_CRATE, Items.COAL, 0);
        context.assertEquals(CRATE_COAL, empty.roomFor(new ItemStack(Items.COAL)), "an empty crate has room for 54 stacks");
        GoodsBoxBlockEntity part = box(context, CRATE.east(), StorageBlocks.GOODS_CRATE, Items.COAL, 100);
        context.assertEquals(CRATE_COAL - 100, part.roomFor(new ItemStack(Items.COAL)), "a part-full crate has room for the rest");
        GoodsBoxBlockEntity full = box(context, CRATE.south(), StorageBlocks.GOODS_CRATE, Items.COAL, CRATE_COAL);
        context.assertEquals(0, full.roomFor(new ItemStack(Items.COAL)), "a full crate has none");
        context.assertEquals(0, part.roomFor(new ItemStack(Items.IRON_INGOT)), "a crate of coal has none for iron");
        context.assertTrue(empty.isEmpty() && part.count() == 100 && full.count() == CRATE_COAL, "nothing moved");
        context.complete();
    }

    @GameTest
    public void aFullCratePassesTheGoodsToTheNextStore(TestContext context) {
        box(context, CRATE, StorageBlocks.GOODS_CRATE, Items.COAL, CRATE_COAL);
        context.setBlockState(CHEST, Blocks.CHEST);
        ChestBlockEntity chest = context.getBlockEntity(CHEST, ChestBlockEntity.class);
        SettlementRecord record = settlement(context, List.of(meantFor(context, CRATE, COAL)), CRATE, CHEST);
        record.economy().pending.put(COAL, 10);
        context.assertTrue(StoreSync.sync(context.getWorld(), record), "synced");
        context.assertEquals(10, chest.count(Items.COAL), "the coal went to the chest");
        context.complete();
    }

    @GameTest
    public void anEmptiedCrateIsFilledAgainWithItsOwnGoods(TestContext context) {
        box(context, CRATE, StorageBlocks.GOODS_CRATE, Items.COAL, 0);
        StoreView coalCrate = view(context, CRATE, meantFor(context, CRATE, COAL));
        context.assertEquals(0, coalCrate.insert(new ItemStack(Items.IRON_INGOT), 8), "iron is not what it is for");
        context.assertEquals(8, coalCrate.insert(new ItemStack(Items.COAL), 8), "coal starts it again");
        box(context, CRATE.east(), StorageBlocks.GOODS_CRATE, Items.COAL, 0);
        StoreGoods fuel = new StoreGoods(context.getAbsolutePos(CRATE.east()), List.of(FUEL), Optional.of(COAL));
        BlockPos fuelAt = context.getAbsolutePos(CRATE.east());
        StoreView fuelCrate = RoutineStores.storeAt(context.getWorld(), fuelAt, fuel, Set.of(Items.COAL, Items.CHARCOAL));
        context.assertEquals(0, fuelCrate.insert(new ItemStack(Items.BREAD), 8), "a fuel crate refuses bread");
        context.assertEquals(0, fuelCrate.insert(new ItemStack(Items.CHARCOAL), 8), "while coal is coming, charcoal waits");
        fuelCrate = RoutineStores.storeAt(context.getWorld(), fuelAt, fuel, Set.of(Items.CHARCOAL));
        context.assertEquals(8, fuelCrate.insert(new ItemStack(Items.CHARCOAL), 8), "with no coal coming, charcoal may start it");
        context.complete();
    }

    @GameTest
    public void anEmptyBoxMeantForNothingTakesNothing(TestContext context) {
        box(context, CRATE, StorageBlocks.GOODS_CRATE, Items.COAL, 0);
        box(context, CRATE.east(), StorageBlocks.GOODS_BASKET, Items.APPLE, 0);
        StoreView crate = view(context, CRATE, StoreGoods.none(context.getAbsolutePos(CRATE)));
        StoreView basket = view(context, CRATE.east(), StoreGoods.none(context.getAbsolutePos(CRATE.east())));
        context.assertEquals(0, crate.insert(new ItemStack(Items.COAL), 8), "an empty crate with no goods refuses coal");
        context.assertEquals(0, basket.insert(new ItemStack(Items.APPLE), 8), "an empty basket with no goods refuses apples");
        context.complete();
    }

    @GameTest
    public void aPlayersOwnCrateOrChestIsNoStore(TestContext context) {
        ServerWorld world = context.getWorld();
        context.setBlockState(CRATE.down(), Blocks.STONE);
        context.setBlockState(CHEST.down(), Blocks.STONE);
        placeByHand(context, CRATE, StorageBlocks.GOODS_CRATE.asItem());
        placeByHand(context, CHEST, Items.CHEST);
        context.getBlockEntity(CRATE, GoodsBoxBlockEntity.class).insert(new ItemStack(Items.COAL), 20);
        context.getBlockEntity(CHEST, ChestBlockEntity.class).setStack(0, new ItemStack(Items.COAL, 20));
        context.assertTrue(RoutineStores.isPlayersOwn(world, context.getAbsolutePos(CRATE)), "the hand-placed crate is the player's");
        context.assertTrue(view(context, CRATE, meantFor(context, CRATE, COAL)) == null, "so it is no store");
        context.assertTrue(view(context, CHEST, StoreGoods.none(context.getAbsolutePos(CHEST))) == null, "nor is the hand-placed chest");
        context.assertFalse(RoutineStores.take(world, context.getAbsolutePos(CHEST), Items.COAL, 1), "an NPC takes nothing from it");
        SettlementRecord record = settlement(context, List.of(meantFor(context, CRATE, COAL)), CRATE, CHEST);
        SettlementEconomy economy = record.economy();
        economy.pending.put(COAL, 5);
        StoreSync.sync(world, record);
        context.assertEquals(20, context.getBlockEntity(CRATE, GoodsBoxBlockEntity.class).count(), "the sync fills neither");
        context.assertEquals(20, context.getBlockEntity(CHEST, ChestBlockEntity.class).count(Items.COAL), "and takes from neither");
        context.assertTrue(economy.stores.isEmpty(), "nor counts them");
        context.complete();
    }

    @GameTest
    public void aPlayersHalfOfADoubleChestMakesThePairTheirs(TestContext context) {
        doubleChest(context);
        PlacedBlocks.mark(context.getWorld(), context.getAbsolutePos(CHEST.east()), PlacedBy.PLAYER);
        context.assertTrue(RoutineStores.isPlayersOwn(context.getWorld(), context.getAbsolutePos(CHEST)), "the settlement half is no store now");
        context.assertTrue(view(context, CHEST, StoreGoods.none(context.getAbsolutePos(CHEST))) == null, "so the pair is no store");
        context.complete();
    }

    // left half at CHEST, right half east of it, both facing north
    private static void doubleChest(TestContext context) {
        BlockState north = Blocks.CHEST.getDefaultState().with(ChestBlock.FACING, Direction.NORTH);
        context.setBlockState(CHEST, north.with(ChestBlock.CHEST_TYPE, ChestType.LEFT));
        context.setBlockState(CHEST.east(), north.with(ChestBlock.CHEST_TYPE, ChestType.RIGHT));
    }

    @GameTest
    public void theSyncSplitsALotAndLosesNothing(TestContext context) {
        box(context, CRATE, StorageBlocks.GOODS_CRATE, Items.COAL, CRATE_COAL - 10);
        context.setBlockState(CHEST, Blocks.CHEST);
        ChestBlockEntity chest = context.getBlockEntity(CHEST, ChestBlockEntity.class);
        SettlementRecord record = settlement(context, List.of(meantFor(context, CRATE, COAL)), CRATE, CHEST);
        record.economy().pending.put(COAL, 40);
        StoreSync.sync(context.getWorld(), record);
        context.assertEquals(CRATE_COAL, context.getBlockEntity(CRATE, GoodsBoxBlockEntity.class).count(), "the crate took its 10 first");
        context.assertEquals(30, chest.count(Items.COAL), "the chest took the other 30");
        context.assertTrue(record.economy().pending.isEmpty(), "nothing left waiting");

        GoodsBoxBlockEntity alone = box(context, CRATE.south(), StorageBlocks.GOODS_CRATE, Items.COAL, CRATE_COAL - 10);
        SettlementRecord crateOnly = settlement(context, List.of(meantFor(context, CRATE.south(), COAL)), CRATE.south());
        crateOnly.economy().pending.put(COAL, 40);
        StoreSync.sync(context.getWorld(), crateOnly);
        context.assertEquals(CRATE_COAL, alone.count(), "a lone crate takes the 10 it has room for");
        context.assertEquals(30, crateOnly.economy().pending.getOrDefault(COAL, 0), "the other 30 wait for the next step");
        context.complete();
    }

    @GameTest
    public void aNamedBrewGoesToAChestNeverACrate(TestContext context) {
        GoodsBoxBlockEntity crate = box(context, CRATE, StorageBlocks.GOODS_CRATE, Items.APPLE, STACK);
        context.setBlockState(CHEST, Blocks.CHEST);
        ChestBlockEntity chest = context.getBlockEntity(CHEST, ChestBlockEntity.class);
        SettlementRecord record = settlement(context, List.of(meantFor(context, CRATE, Registries.ITEM.getId(Items.APPLE))), CRATE, CHEST);
        ItemStack named = new ItemStack(Items.APPLE);
        named.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Golden Delicious"));
        record.economy().work.addLot(named, 3);
        StoreSync.sync(context.getWorld(), record);
        context.assertEquals(STACK, crate.count(), "the crate of apples took none of the named ones");
        ItemStack stored = chest.getStack(0);
        context.assertTrue(stored.getCount() == 3 && stored.contains(DataComponentTypes.CUSTOM_NAME), "they went to the chest as they are");
        context.complete();
    }

    @GameTest
    public void aCrateAndADoubleChestAreEachCountedOnce(TestContext context) {
        box(context, CRATE, StorageBlocks.GOODS_CRATE, Items.COAL, 100);
        doubleChest(context);
        context.getBlockEntity(CHEST.east(), ChestBlockEntity.class).setStack(0, new ItemStack(Items.COAL, 20));
        SettlementRecord record = settlement(context, List.of(), CRATE, CHEST, CHEST.east());
        StoreSync.sync(context.getWorld(), record);
        context.assertEquals(Map.of(COAL, 120), Map.copyOf(record.economy().stores), "100 in the crate and 20 in the pair, counted once each");
        StoreView pair = view(context, CHEST, StoreGoods.none(context.getAbsolutePos(CHEST)));
        context.assertEquals(20, pair.count(Items.COAL), "either half sees the whole pair");
        context.assertTrue(pair.take(Items.COAL, 4), "taking from the pair works");
        context.assertEquals(16, context.getBlockEntity(CHEST.east(), ChestBlockEntity.class).count(Items.COAL), "from the half that held it");
        context.complete();
    }

    @GameTest
    public void aBarrelStillWorksAsAStore(TestContext context) {
        context.setBlockState(CHEST, Blocks.BARREL);
        BarrelBlockEntity barrel = context.getBlockEntity(CHEST, BarrelBlockEntity.class);
        StoreView view = view(context, CHEST, StoreGoods.none(context.getAbsolutePos(CHEST)));
        context.assertTrue(view.deposit(new ItemStack(Items.BREAD, 10)).isEmpty(), "bread goes in");
        context.assertTrue(view.take(Items.BREAD, 4), "and comes out");
        context.assertEquals(6, barrel.count(Items.BREAD), "six are left");
        context.complete();
    }

    @GameTest
    public void anUnopenedLootChestRollsBeforeGoodsGoIn(TestContext context) {
        ServerWorld world = context.getWorld();
        context.setBlockState(CHEST, Blocks.CHEST);
        ChestBlockEntity chest = context.getBlockEntity(CHEST, ChestBlockEntity.class);
        chest.setLootTable(LootTables.SIMPLE_DUNGEON_CHEST, 1L);
        StoreView view = view(context, CHEST, StoreGoods.none(context.getAbsolutePos(CHEST)));
        RoutineStores.rollLoot(world, context.getAbsolutePos(CHEST));
        context.assertTrue(view.deposit(new ItemStack(Items.COD, 3)).isEmpty(), "an NPC's deposit goes in");
        context.assertTrue(chest.getLootTable() == null && chest.count(Items.COD) == 3, "after the loot was rolled");

        context.setBlockState(CHEST.south(), Blocks.CHEST);
        ChestBlockEntity synced = context.getBlockEntity(CHEST.south(), ChestBlockEntity.class);
        synced.setLootTable(LootTables.SIMPLE_DUNGEON_CHEST, 2L);
        SettlementRecord record = settlement(context, List.of(), CHEST.south());
        record.economy().pending.put(Registries.ITEM.getId(Items.COD), 3);
        StoreSync.sync(world, record);
        context.assertTrue(synced.getLootTable() == null && synced.count(Items.COD) == 3, "the sync rolls the loot before it puts goods in");
        context.complete();
    }

    @GameTest
    public void aCrateRefusesWhatItCannotHoldAndTheNpcKeepsIt(TestContext context) {
        box(context, CRATE, StorageBlocks.GOODS_CRATE, Items.COAL, 0);
        Identifier sword = Registries.ITEM.getId(Items.IRON_SWORD);
        StoreView view = view(context, CRATE, new StoreGoods(context.getAbsolutePos(CRATE), List.of(sword), Optional.empty()));
        ItemStack left = view.deposit(new ItemStack(Items.IRON_SWORD));
        context.assertTrue(left.isOf(Items.IRON_SWORD) && left.getCount() == 1, "a sword is not crate goods, so it stays out");
        context.assertTrue(context.getBlockEntity(CRATE, GoodsBoxBlockEntity.class).isEmpty(), "and the crate stays empty");
        context.complete();
    }

    // The stores' holdings as a site counts them: a player's own store is no store, so it never shows
    private static List<SiteStock.Holding> held(TestContext context, BlockPos... stores) {
        List<SiteStock.Holding> held = new ArrayList<>();
        for (BlockPos store : stores) {
            BlockPos at = context.getAbsolutePos(store);
            StoreView view = RoutineStores.storeAt(context.getWorld(), at, StoreGoods.none(at));
            if (view != null)
                view.forEachHeld((stack, count) -> held.add(new SiteStock.Holding(at, stack.getItem(), count)));
        }
        return held;
    }

    private static boolean isFuel(ItemStack stack) {
        return Fuel.COAL.burns.test(stack.getItem());
    }

    @GameTest
    public void aSmithFiresEightOrdersFromOneCoalOfTheArmsForgeCrate(TestContext context) {
        StructureTemplate room = context.getWorld().getStructureTemplateManager().getTemplate(ARMS_FORGE)
                .orElseThrow(() -> new AssertionError("no template " + ARMS_FORGE));
        StructureTemplate.StructureBlockInfo info = room.getInfosForBlock(BlockPos.ORIGIN, new StructurePlacementData(), StorageBlocks.GOODS_CRATE)
                .stream().filter(block -> block.pos().equals(ARMS_FORGE_CRATE)).findFirst()
                .orElseThrow(() -> new AssertionError("no crate at " + ARMS_FORGE_CRATE));
        context.assertTrue(info.nbt() != null && info.nbt().getString(GoodsBoxBlockEntity.ITEM_KEY, "").equals(COAL.toString()),
                "the arms forge crate holds coal");
        int stocked = info.nbt().getInt("count", 0);
        GoodsBoxBlockEntity crate = box(context, CRATE, StorageBlocks.GOODS_CRATE, Items.COAL, stocked);
        BlockPos at = context.getAbsolutePos(CRATE);

        StationFuel fuels = new StationFuel();
        context.assertTrue(fuels.needsFetch(Fuel.COAL), "a cold forge needs fuel");
        context.assertEquals(at, StationFuel.source(held(context, CRATE), at, Fuel.COAL), "the crate is where the coal is");
        context.assertTrue(RoutineStores.takeFrom(context.getWorld(), at, GoodsBoxStoreTests::isFuel) == Items.COAL, "the smith takes one coal");
        fuels.stoke(Fuel.COAL);
        for (int order = 0; order < Fuel.COAL.orders; order++) {
            context.assertFalse(fuels.needsFetch(Fuel.COAL), "still fired for order " + (order + 1));
            fuels.burn(Fuel.COAL);
        }
        context.assertTrue(fuels.needsFetch(Fuel.COAL), "the ninth order needs another coal");
        context.assertEquals(stocked - 1, crate.count(), "eight orders cost the crate one coal");
        context.complete();
    }

    @GameTest
    public void charcoalFiresTheForgeToo(TestContext context) {
        GoodsBoxBlockEntity crate = box(context, CRATE, StorageBlocks.GOODS_CRATE, Items.CHARCOAL, 10);
        BlockPos at = context.getAbsolutePos(CRATE);
        context.assertEquals(at, StationFuel.source(held(context, CRATE), at, Fuel.COAL), "a crate of charcoal is a source");
        context.assertTrue(RoutineStores.takeFrom(context.getWorld(), at, GoodsBoxStoreTests::isFuel) == Items.CHARCOAL, "one charcoal is taken");
        StationFuel fuels = new StationFuel();
        fuels.stoke(Fuel.COAL);
        context.assertEquals(Fuel.COAL.orders, fuels.left(Fuel.COAL), "it lasts as long as coal");
        context.assertEquals(9, crate.count(), "nine are left");
        context.complete();
    }

    @GameTest
    public void whatASmithHasLeftToBurnSurvivesSaving(TestContext context) {
        NpcEntity npc = context.spawnEntity(EntitiesME.NPC, new BlockPos(1, 2, 1));
        npc.setPersistent();
        npc.getStationFuel().stoke(Fuel.COAL);
        npc.getStationFuel().burn(Fuel.COAL);
        npc.getStationFuel().burn(Fuel.COAL);
        var registries = context.getWorld().getRegistryManager();
        NbtWriteView view = NbtWriteView.create(ErrorReporter.EMPTY, registries);
        npc.writeData(view);
        NbtCompound saved = view.getNbt().copy();
        // Read into an npc that never joins the world, so the saved UUID clashes with nothing
        NpcEntity loaded = EntitiesME.NPC.create(context.getWorld(), SpawnReason.LOAD);
        context.assertTrue(loaded != null, "an npc to load into");
        loaded.readData(NbtReadView.create(ErrorReporter.EMPTY, registries, saved));
        context.assertEquals(Fuel.COAL.orders - 2, loaded.getStationFuel().left(Fuel.COAL), "six orders left after a save and load");
        context.assertTrue(loaded.getStationFuel().needsFetch(Fuel.WOOD), "and no planks were made up");
        npc.discard();
        context.complete();
    }

    @GameTest
    public void aForgeWithNoFuelAnywhereStillWorks(TestContext context) {
        context.setBlockState(CHEST, Blocks.CHEST);
        context.getBlockEntity(CHEST, ChestBlockEntity.class).setStack(0, new ItemStack(Items.IRON_ORE, 8));
        BlockPos at = context.getAbsolutePos(CHEST);
        context.assertTrue(StationFuel.source(held(context, CHEST), at, Fuel.COAL) == null, "no coal or charcoal anywhere");
        context.assertTrue(StationFuel.firesWithoutFuel(Fuel.COAL), "so the forge counts as fired and the order goes ahead");
        StationFuel cold = new StationFuel();
        cold.burn(Fuel.COAL);
        context.assertTrue(cold.left(Fuel.COAL) == 0 && cold.needsFetch(Fuel.COAL), "finishing an order unfired leaves nothing owed");
        context.assertFalse(StationFuel.firesWithoutFuel(Fuel.WOOD), "an oven keeps its own wood rule");
        context.complete();
    }

    @GameTest
    public void aSmithLeavesTheLogsAlone(TestContext context) {
        // A chest, since crates take no logs
        context.setBlockState(CHEST, Blocks.CHEST);
        ChestBlockEntity chest = context.getBlockEntity(CHEST, ChestBlockEntity.class);
        chest.setStack(0, new ItemStack(Items.OAK_LOG, STACK));
        BlockPos at = context.getAbsolutePos(CHEST);
        context.assertTrue(StationFuel.source(held(context, CHEST), at, Fuel.COAL) == null, "logs are no fuel for a forge");
        context.assertEquals(at, StationFuel.source(held(context, CHEST), at, Fuel.WOOD), "though an oven would burn them");
        context.assertTrue(RoutineStores.takeFrom(context.getWorld(), at, GoodsBoxStoreTests::isFuel) == null, "and the smith takes none");
        context.assertEquals(STACK, chest.count(Items.OAK_LOG), "every log stays");
        context.complete();
    }

    @GameTest
    public void aSmithNeverTakesCoalFromAPlayersCrate(TestContext context) {
        context.setBlockState(CRATE.down(), Blocks.STONE);
        placeByHand(context, CRATE, StorageBlocks.GOODS_CRATE.asItem());
        context.getBlockEntity(CRATE, GoodsBoxBlockEntity.class).insert(new ItemStack(Items.CHARCOAL), 20);
        BlockPos at = context.getAbsolutePos(CRATE);
        context.assertTrue(StationFuel.source(held(context, CRATE), at, Fuel.COAL) == null, "the player's charcoal is not the settlement's");
        context.assertTrue(RoutineStores.takeFrom(context.getWorld(), at, GoodsBoxStoreTests::isFuel) == null, "so none is taken");
        context.assertEquals(20, context.getBlockEntity(CRATE, GoodsBoxBlockEntity.class).count(), "all 20 stay");
        context.complete();
    }

    @GameTest
    public void aSmithWhoCannotReachItsCoalGoesOnUnfired(TestContext context) {
        box(context, CRATE, StorageBlocks.GOODS_CRATE, Items.COAL, 10);
        box(context, CRATE.east(3), StorageBlocks.GOODS_CRATE, Items.CHARCOAL, 10);
        BlockPos near = context.getAbsolutePos(CRATE);
        BlockPos far = context.getAbsolutePos(CRATE.east(3));
        List<SiteStock.Holding> held = held(context, CRATE, CRATE.east(3));
        context.assertTrue(StationFuel.skipsUnreachable(Fuel.COAL), "a forge goes on when its coal can't be reached");
        context.assertFalse(StationFuel.skipsUnreachable(Fuel.WOOD), "an oven gives the order up, as before");
        context.assertEquals(near, StationFuel.source(held, near, Fuel.COAL, Set.of()), "the nearest coal first");
        context.assertEquals(far, StationFuel.source(held, near, Fuel.COAL, Set.of(near)), "then the next nearest once that one can't be reached");
        context.assertTrue(StationFuel.source(held, near, Fuel.COAL, Set.of(near, far)) == null,
                "and none when neither can, so it goes to the station");
        context.complete();
    }

    @GameTest
    public void aStoreNamedByTwoPiecesKeepsTheLastGoods(TestContext context) {
        BlockPos at = context.getAbsolutePos(CRATE);
        StoreGoods first = new StoreGoods(at, List.of(COAL), Optional.of(COAL));
        StoreGoods last = new StoreGoods(at, List.of(FUEL), Optional.of(COAL));
        StoreGoods other = new StoreGoods(context.getAbsolutePos(CHEST), List.of(COAL), Optional.empty());
        context.assertEquals(List.of(last, other), StoreGoods.lastPerPosition(List.of(first, other, last)),
                "one entry per position, the last one named, in first-seen order");
        context.complete();
    }
}
