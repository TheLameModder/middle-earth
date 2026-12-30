package net.sevenstars.middleearth.datageneration.providers;

import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricBlockLootTableProvider;
import net.minecraft.block.Block;
import net.minecraft.block.Blocks;
import net.minecraft.component.ComponentType;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.Enchantments;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.loot.LootPool;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.condition.BlockStatePropertyLootCondition;
import net.minecraft.loot.condition.EntityPropertiesLootCondition;
import net.minecraft.loot.condition.LocationCheckLootCondition;
import net.minecraft.loot.condition.LootCondition;
import net.minecraft.loot.condition.MatchToolLootCondition;
import net.minecraft.loot.condition.RandomChanceLootCondition;
import net.minecraft.loot.condition.TableBonusLootCondition;
import net.minecraft.loot.context.LootContext;
import net.minecraft.loot.context.LootContextParameters;
import net.minecraft.loot.entry.AlternativeEntry;
import net.minecraft.loot.entry.ItemEntry;
import net.minecraft.loot.entry.LeafEntry;
import net.minecraft.loot.entry.LootPoolEntry;
import net.minecraft.loot.function.ApplyBonusLootFunction;
import net.minecraft.loot.function.ConditionalLootFunction;
import net.minecraft.loot.function.CopyComponentsLootFunction;
import net.minecraft.loot.function.CopyStateLootFunction;
import net.minecraft.loot.function.SetCountLootFunction;
import net.minecraft.loot.function.SetNameLootFunction;
import net.minecraft.loot.provider.number.ConstantLootNumberProvider;
import net.minecraft.loot.provider.number.UniformLootNumberProvider;
import net.minecraft.predicate.StatePredicate;
import net.minecraft.predicate.entity.EntityPredicate;
import net.minecraft.predicate.entity.LocationPredicate;
import net.minecraft.predicate.item.ItemPredicate;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.ItemTags;
import net.minecraft.state.property.Property;
import net.minecraft.text.Text;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.BlockRegistryME;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.block.registration.NatureBlockRegistryME;
import net.sevenstars.middleearth.block.registration.StoneGravelsME;
import net.sevenstars.middleearth.block.special.gems.GemKind;
import net.sevenstars.middleearth.block.special.gems.GemOreBlock;
import net.sevenstars.middleearth.datageneration.content.loot_tables.CropDrops;
import net.sevenstars.middleearth.datageneration.content.loot_tables.RuinDrops;
import net.sevenstars.middleearth.features.boardgames.BoardGames;
import net.sevenstars.middleearth.features.cooking.CookingBlocks;
import net.sevenstars.middleearth.features.cooking.brew.BrewBlocks;
import net.sevenstars.middleearth.features.cooking.brew.Dorwinion;
import net.sevenstars.middleearth.features.cooking.CookingItems;
import net.sevenstars.middleearth.features.cooking.salt.SaltBlocks;
import net.sevenstars.middleearth.features.crystals.LuminousBlocks;
import net.sevenstars.middleearth.features.farming.stake.StakedCrops;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.ruinworks.RuinWorks;
import net.sevenstars.middleearth.features.water.ice.RiverIceBlocks;
import net.sevenstars.middleearth.features.wildlife.EastPlants;
import net.sevenstars.middleearth.item.DataComponentTypesME;
import net.sevenstars.middleearth.item.FoodItemsME;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Drops for the farm, craft and ruin blocks: berry bushes, crops, staked crops, two-block plants, the game boards,
 * crystals, rock salt, the gem ore, layers, statues, vessels, kegs, the ruined smithing stations, and the vanilla oak
 * leaves, which grow no apples in Middle-earth. The plant data lives in CropDrops and the ruins in RuinDrops.
 */
public abstract class CraftAndFarmLootTables extends FabricBlockLootTableProvider {
    private static final float SEED_PROBABILITY = 0.5714286F;
    private static final int SEED_EXTRA = 3;
    private static final int MAX_LAYERS = 8;
    // vanilla's apple odds from oak leaves, by fortune level
    private static final float[] APPLE_CHANCES = {0.005F, 0.0055555557F, 0.00625F, 0.008333334F, 0.025F};

    private static final List<Block> LOWER_HALF_DROPS = List.of(EastPlants.FIREWEED, EastPlants.GLADDEN, EastPlants.MEADOWSWEET,
        EastPlants.PURPLE_LOOSESTRIFE, EastPlants.STEPPE_PEONY, NatureBlockRegistryME.AEGLOS_BUSH, DecorativeBlockRegistryME.STANDING_MIRROR);
    private static final List<Block> STATUES = List.of(DecorativeBlockRegistryME.DIORITE_STATUE, DecorativeBlockRegistryME.GABBRO_STATUE,
        DecorativeBlockRegistryME.NOLDORIN_STATUE, DecorativeBlockRegistryME.ZIGILABAN_STATUE);
    private static final List<Block> BROKEN_VESSELS = List.of(RuinWorks.BROKEN_BURIAL_URN, RuinWorks.BROKEN_DWARVEN_VASE,
        RuinWorks.BROKEN_HOLLY_AMPHORA, RuinWorks.BROKEN_NOLDORIN_VASE, RuinWorks.BROKEN_RATION_JAR);

    private record Vessel(Block vessel, Item shard, int shards) {}

    private static final List<Vessel> VESSELS = List.of(new Vessel(RuinWorks.BURIAL_URN, RuinWorks.CARDOLAN_POTTERY_SHARD, 6),
        new Vessel(DecorativeBlockRegistryME.DWARVEN_VASE, RuinWorks.DWARVEN_POTTERY_SHARD, 4),
        new Vessel(RuinWorks.HOLLY_AMPHORA, RuinWorks.EREGION_POTTERY_SHARD, 6),
        new Vessel(RuinWorks.RATION_JAR, RuinWorks.FEANOREAN_POTTERY_SHARD, 5));

    protected CraftAndFarmLootTables(FabricDataOutput output, CompletableFuture<RegistryWrapper.WrapperLookup> registries) {
        super(output, registries);
    }

    protected void craftAndFarmDrops() {
        plantDrops();
        // four-part boards drop from the near-left part only, so breaking one part gives back one board, not one per part
        for (Block board : BoardGames.BOARDS) addDrop(board, stateDrops(board, "part", "0"));
        for (Block block : LOWER_HALF_DROPS) addDrop(block, stateDrops(block, "half", "lower"));
        addDrop(EastPlants.FEATHER_GRASS, LootTable.builder().pool(stateDropPool(EastPlants.FEATHER_GRASS, "half", "lower")
            .conditionally(createWithShearsCondition())));
        addDrop(CookingBlocks.ROASTING_SPIT, stateDrops(CookingBlocks.ROASTING_SPIT, "part", "head"));
        stoneAndCrystalDrops();
        vesselAndStatueDrops();
        for (RuinDrops.Ruin ruin : RuinDrops.RUINS) addDrop(ruin.station(), ruinDrops(ruin));
        addDrop(BrewBlocks.KEG, componentDrops(BrewBlocks.KEG, DataComponentTypesME.KEG_CONTENTS, Dorwinion.KEG_WOOD));
        addDrop(BrewBlocks.BIG_KEG, componentDrops(BrewBlocks.BIG_KEG, Dorwinion.KEG_WOOD));
        addDrop(Blocks.OAK_LEAVES, leavesWithoutMiddleEarthApples(Blocks.OAK_LEAVES, Blocks.OAK_SAPLING));
        addDrop(Blocks.DARK_OAK_LEAVES, leavesWithoutMiddleEarthApples(Blocks.DARK_OAK_LEAVES, Blocks.DARK_OAK_SAPLING));
    }

    private void plantDrops() {
        for (CropDrops.BushDrop bush : CropDrops.BUSHES) addDrop(bush.bush(), bushDrops(bush));
        Block nightshade = NatureBlockRegistryME.NIGHTSHADE;
        Item berries = FoodItemsME.NIGHTSHADE_BERRIES;
        addDrop(nightshade, applyExplosionDecay(nightshade, LootTable.builder()
            .pool(pool().conditionally(state(nightshade, "age", "3")).with(ItemEntry.builder(berries)).apply(count(1, 2)))
            .pool(pool().conditionally(state(nightshade, "age", "3").invert()).with(ItemEntry.builder(berries)))));
        for (CropDrops.RipeCropDrop crop : CropDrops.RIPE_CROPS) addDrop(crop.crop(), ripeCropDrops(crop));
        for (CropDrops.RootCropDrop crop : CropDrops.ROOT_CROPS) addDrop(crop.crop(), rootCropDrops(crop));
        for (CropDrops.StakedDrop staked : CropDrops.STAKED) addDrop(staked.crop(), stakedDrops(staked));
    }

    private void stoneAndCrystalDrops() {
        addDrop(RiverIceBlocks.ICE_PAN, silkTouchOnly(RiverIceBlocks.ICE_PAN_ITEM));
        addDrop(RiverIceBlocks.SHEET_ICE, silkTouchOnly(Items.ICE));
        for (Block bud : List.of(LuminousBlocks.SMALL_LUMINOUS_BUD, LuminousBlocks.MEDIUM_LUMINOUS_BUD, LuminousBlocks.LARGE_LUMINOUS_BUD)) {
            addDrop(bud, silkTouchOnly(bud.asItem()));
        }
        addDrop(SaltBlocks.PINK_ROCK_SALT, saltDrops(SaltBlocks.PINK_ROCK_SALT, SaltBlocks.PINK_SALT));
        addDrop(SaltBlocks.WHITE_ROCK_SALT, saltDrops(SaltBlocks.WHITE_ROCK_SALT, CookingItems.SALT));
        addDrop(LuminousBlocks.LUMINOUS_CRYSTAL_CLUSTER, clusterDrops(LuminousBlocks.LUMINOUS_CRYSTAL_CLUSTER, LuminousBlocks.LUMINOUS_SHARD));
        addDrop(NatureBlockRegistryME.GEM_ORE, gemOreDrops(NatureBlockRegistryME.GEM_ORE));
        for (StoneGravelsME.Gravel gravel : StoneGravelsME.ALL) addDrop(gravel.layer(), layerDrops(gravel.layer()));
        addDrop(BlockRegistryME.PALE_ASH_LAYER, layerDrops(BlockRegistryME.PALE_ASH_LAYER));
    }

    private void vesselAndStatueDrops() {
        for (Vessel vessel : VESSELS) addDrop(vessel.vessel(), vesselDrops(vessel));
        Block noldorinVase = DecorativeBlockRegistryME.NOLDORIN_VASE;
        addDrop(noldorinVase, LootTable.builder().pool(addSurvivesExplosionCondition(noldorinVase, pool()
            .with(ItemEntry.builder(noldorinVase).apply(copyState(noldorinVase, "mended"))))));
        for (Block broken : BROKEN_VESSELS) {
            addDrop(broken, LootTable.builder().pool(pool().with(ItemEntry.builder(broken).apply(copyState(broken, "shards")))));
        }
        for (Block statue : STATUES) addDrop(statue, statueDrops(statue));
    }

    private LootTable.Builder bushDrops(CropDrops.BushDrop bush) {
        Block block = bush.bush();
        LootTable.Builder table = LootTable.builder()
            .pool(pool().conditionally(state(block, "age", "3")).with(ItemEntry.builder(bush.ripe()))
                .apply(count(2, 3)).apply(ApplyBonusLootFunction.uniformBonusCount(fortune())))
            .pool(pool().conditionally(state(block, "age", "2")).with(ItemEntry.builder(bush.halfRipe()))
                .apply(count(1, 2)).apply(ApplyBonusLootFunction.uniformBonusCount(fortune())));
        if (bush.seeds() != null) {
            table.pool(pool().conditionally(state(block, "age", "3")).conditionally(RandomChanceLootCondition.builder(bush.seedChance()))
                .with(ItemEntry.builder(bush.seeds())));
        }
        return applyExplosionDecay(block, table);
    }

    private LootTable.Builder ripeCropDrops(CropDrops.RipeCropDrop crop) {
        Block block = crop.crop();
        String ripe = Integer.toString(crop.ripeAge());
        LeafEntry.Builder<?> produce = ItemEntry.builder(crop.produce());
        if (crop.produceMax() > 1) produce.apply(count(1, crop.produceMax()));
        return applyExplosionDecay(block, LootTable.builder()
            .pool(pool().conditionally(state(block, "age", ripe)).with(produce))
            .pool(pool().conditionally(state(block, "age", ripe)).with(ItemEntry.builder(crop.seeds())
                .apply(ApplyBonusLootFunction.binomialWithBonusCount(fortune(), SEED_PROBABILITY, SEED_EXTRA))))
            .pool(pool().conditionally(state(block, "age", ripe).invert()).with(ItemEntry.builder(crop.seeds()))));
    }

    private LootTable.Builder rootCropDrops(CropDrops.RootCropDrop crop) {
        Block block = crop.crop();
        return applyExplosionDecay(block, LootTable.builder()
            .pool(pool().with(ItemEntry.builder(crop.produce())))
            .pool(pool().conditionally(state(block, "age", Integer.toString(crop.ripeAge()))).with(ItemEntry.builder(crop.produce())
                .apply(ApplyBonusLootFunction.binomialWithBonusCount(fortune(), SEED_PROBABILITY, SEED_EXTRA)))));
    }

    private LootTable.Builder stakedDrops(CropDrops.StakedDrop staked) {
        Block block = staked.crop();
        return LootTable.builder()
            .pool(pool().with(ItemEntry.builder(StakedCrops.CROP_STAKE_ITEM)))
            .pool(pool().conditionally(state(block, "age", "3")).with(ItemEntry.builder(staked.seeds()).apply(count(1, 2))))
            .pool(pool().conditionally(state(block, "age", "3")).with(ItemEntry.builder(staked.produce())
                .apply(count(staked.produceMin(), staked.produceMax()))));
    }

    private LootTable.Builder silkTouchOnly(Item item) {
        return LootTable.builder().pool(pool().conditionally(createSilkTouchCondition()).with(ItemEntry.builder(item)));
    }

    private LootTable.Builder saltDrops(Block rock, Item salt) {
        return dropsWithSilkTouch(rock, applyExplosionDecay(rock, ItemEntry.builder(salt).apply(count(1, 3))
            .apply(ApplyBonusLootFunction.oreDrops(fortune()))));
    }

    // as vanilla amethyst: silk touch takes the cluster, a pickaxe two shards with fortune, anything else one
    private LootTable.Builder clusterDrops(Block cluster, Item shard) {
        RegistryWrapper.Impl<Item> items = this.registries.getOrThrow(RegistryKeys.ITEM);
        return LootTable.builder().pool(pool().with(AlternativeEntry.builder(
            ItemEntry.builder(cluster).conditionally(createSilkTouchCondition()),
            ItemEntry.builder(shard).apply(SetCountLootFunction.builder(ConstantLootNumberProvider.create(2.0F)))
                .apply(ApplyBonusLootFunction.oreDrops(fortune()))
                .conditionally(MatchToolLootCondition.builder(ItemPredicate.Builder.create().tag(items, ItemTags.CLUSTER_MAX_HARVESTABLES))),
            applyExplosionDecay(cluster, ItemEntry.builder(shard).apply(SetCountLootFunction.builder(ConstantLootNumberProvider.create(1.0F)))))));
    }

    // one raw gem of the kind the ore holds
    private LootTable.Builder gemOreDrops(Block ore) {
        GemKind[] kinds = GemKind.values();
        LootPoolEntry.Builder<?>[] gems = new LootPoolEntry.Builder<?>[kinds.length];
        for (int i = 0; i < kinds.length; i++) {
            Item raw = Registries.ITEM.get(MiddleEarth.id("raw_" + kinds[i].asString()));
            if (raw == Items.AIR) throw new IllegalStateException("no raw gem for " + kinds[i].asString());
            gems[i] = applyExplosionDecay(ore, ItemEntry.builder(raw)
                .conditionally(BlockStatePropertyLootCondition.builder(ore).properties(StatePredicate.Builder.create().exactMatch(GemOreBlock.GEM, kinds[i])))
                .apply(ApplyBonusLootFunction.oreDrops(fortune())));
        }
        return LootTable.builder().pool(pool().with(AlternativeEntry.builder(gems)));
    }

    // as vanilla snow: one item per layer, and only when something breaks it
    private LootTable.Builder layerDrops(Block layer) {
        LootPoolEntry.Builder<?>[] counts = new LootPoolEntry.Builder<?>[MAX_LAYERS];
        counts[0] = ItemEntry.builder(layer).conditionally(state(layer, "layers", "1"));
        for (int layers = 2; layers < MAX_LAYERS; layers++) {
            counts[layers - 1] = ItemEntry.builder(layer).apply(SetCountLootFunction.builder(ConstantLootNumberProvider.create(layers)))
                .conditionally(state(layer, "layers", Integer.toString(layers)));
        }
        counts[MAX_LAYERS - 1] = ItemEntry.builder(layer).apply(SetCountLootFunction.builder(ConstantLootNumberProvider.create(MAX_LAYERS)));
        return LootTable.builder().pool(pool()
            .conditionally(EntityPropertiesLootCondition.builder(LootContext.EntityReference.THIS, EntityPredicate.Builder.create()))
            .with(AlternativeEntry.builder(AlternativeEntry.builder(counts))));
    }

    // a mended vessel that cracks again breaks into shards; otherwise it drops whole, keeping its mending
    private LootTable.Builder vesselDrops(Vessel vessel) {
        Block block = vessel.vessel();
        StatePredicate.Builder crackedAndMended = StatePredicate.Builder.create()
            .exactMatch(property(block, "cracked"), "true").exactMatch(property(block, "mended"), "true");
        return LootTable.builder().pool(pool().with(AlternativeEntry.builder(
            ItemEntry.builder(vessel.shard()).conditionally(BlockStatePropertyLootCondition.builder(block).properties(crackedAndMended))
                .apply(SetCountLootFunction.builder(ConstantLootNumberProvider.create(vessel.shards()))),
            addSurvivesExplosionCondition(block, ItemEntry.builder(block).apply(copyState(block, "mended"))))));
    }

    // the lower half drops, keeping its wear, age and moss, and a worn statue is named for its condition
    private LootTable.Builder statueDrops(Block statue) {
        String key = "item." + MiddleEarth.MOD_ID + "." + Registries.BLOCK.getId(statue).getPath();
        LeafEntry.Builder<?> entry = ItemEntry.builder(statue).conditionally(state(statue, "half", "lower"));
        entry.apply(copyState(statue, "condition").conditionally(state(statue, "condition", "intact").invert()));
        entry.apply(copyState(statue, "aged").conditionally(state(statue, "aged", "true")));
        entry.apply(copyState(statue, "mossy").conditionally(state(statue, "mossy", "true")));
        for (String worn : List.of("cracked", "ruined", "broken")) {
            entry.apply(SetNameLootFunction.builder(Text.translatable(key + "." + worn), SetNameLootFunction.Target.ITEM_NAME)
                .conditionally(state(statue, "condition", worn)));
        }
        return LootTable.builder().pool(addSurvivesExplosionCondition(statue, pool().with(entry)));
    }

    private LootTable.Builder ruinDrops(RuinDrops.Ruin ruin) {
        Block block = ruin.station();
        LootTable.Builder table = LootTable.builder();
        for (RuinDrops.Yield yield : ruin.yields()) {
            StatePredicate.Builder at = StatePredicate.Builder.create();
            for (String pair : yield.state()) {
                String[] kv = pair.split("=");
                at.exactMatch(property(block, kv[0]), kv[1]);
            }
            LeafEntry.Builder<?> entry = ItemEntry.builder(yield.item());
            if (yield.max() > 1) {
                entry.apply(yield.min() == yield.max()
                    ? SetCountLootFunction.builder(ConstantLootNumberProvider.create(yield.max())) : count(yield.min(), yield.max()));
            }
            table.pool(pool().conditionally(BlockStatePropertyLootCondition.builder(block).properties(at)).with(entry));
        }
        return table;
    }

    private LootTable.Builder componentDrops(Block block, ComponentType<?>... components) {
        CopyComponentsLootFunction.Builder copy = CopyComponentsLootFunction.blockEntity(LootContextParameters.BLOCK_ENTITY);
        for (ComponentType<?> component : components) copy.include(component);
        return LootTable.builder().pool(addSurvivesExplosionCondition(block, pool().with(ItemEntry.builder(block).apply(copy))));
    }

    // vanilla oak leaves, except that apples only fall outside Middle-earth, where fruit trees bear their own
    private LootTable.Builder leavesWithoutMiddleEarthApples(Block leaves, Block sapling) {
        return leavesDrops(leaves, sapling, SAPLING_DROP_CHANCE).pool(pool()
            .conditionally(createWithoutShearsOrSilkTouchCondition())
            .conditionally(LocationCheckLootCondition.builder(LocationPredicate.Builder.createDimension(DimensionRegistryME.ME_WORLD_KEY)).invert())
            .with(addSurvivesExplosionCondition(leaves, ItemEntry.builder(Items.APPLE))
                .conditionally(TableBonusLootCondition.builder(fortune(), APPLE_CHANCES))));
    }

    private LootTable.Builder stateDrops(Block block, String property, String value) {
        return LootTable.builder().pool(stateDropPool(block, property, value));
    }

    private LootPool.Builder stateDropPool(Block block, String property, String value) {
        return addSurvivesExplosionCondition(block, pool().conditionally(state(block, property, value)).with(ItemEntry.builder(block)));
    }

    private RegistryEntry<Enchantment> fortune() {
        return this.registries.getOrThrow(RegistryKeys.ENCHANTMENT).getOrThrow(Enchantments.FORTUNE);
    }

    private static LootPool.Builder pool() {
        return LootPool.builder().rolls(ConstantLootNumberProvider.create(1.0F));
    }

    private static ConditionalLootFunction.Builder<?> count(int min, int max) {
        return SetCountLootFunction.builder(UniformLootNumberProvider.create(min, max));
    }

    private static CopyStateLootFunction.Builder copyState(Block block, String property) {
        return CopyStateLootFunction.builder(block).addProperty(property(block, property));
    }

    private static LootCondition.Builder state(Block block, String property, String value) {
        return BlockStatePropertyLootCondition.builder(block).properties(StatePredicate.Builder.create().exactMatch(property(block, property), value));
    }

    // properties are named as they appear in the block state, so a renamed one stops datagen here
    private static Property<?> property(Block block, String name) {
        Property<?> property = block.getStateManager().getProperty(name);
        if (property == null) throw new IllegalStateException(Registries.BLOCK.getId(block) + " has no " + name + " property");
        return property;
    }
}
