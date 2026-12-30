package net.sevenstars.middleearth.datageneration.content.loot_tables;

import net.sevenstars.middleearth.features.farming.FarmingItems;

import net.sevenstars.middleearth.features.farming.FarmingBlocks;

import net.sevenstars.middleearth.features.farming.block.crop.BellpepperCropBlock;
import net.sevenstars.middleearth.features.farming.block.crop.CucumberCropBlock;
import net.sevenstars.middleearth.features.farming.block.crop.FlaxCropBlock;
import net.sevenstars.middleearth.features.farming.block.crop.GarlicCropBlock;
import net.sevenstars.middleearth.features.farming.block.crop.LeekCropBlock;
import net.sevenstars.middleearth.features.farming.block.crop.LettuceCropBlock;
import net.sevenstars.middleearth.features.farming.block.crop.OnionCropBlock;
import net.sevenstars.middleearth.features.farming.block.crop.PipeweedCropBlock;
import net.sevenstars.middleearth.features.farming.block.crop.TomatoCropBlock;

import net.sevenstars.middleearth.block.registration.NatureBlockRegistryME;
import net.sevenstars.middleearth.features.cooking.CookingBlocks;
import net.sevenstars.middleearth.features.cooking.CookingItems;
import net.sevenstars.middleearth.features.cooking.barley.BarleyBlocks;
import net.sevenstars.middleearth.features.cooking.barley.BarleyItems;
import net.sevenstars.middleearth.features.cooking.berry.BerryBlocks;
import net.sevenstars.middleearth.features.cooking.berry.BerryItems;
import net.sevenstars.middleearth.features.cooking.brew.BrewBlocks;
import net.sevenstars.middleearth.features.cooking.brew.BrewItems;
import net.sevenstars.middleearth.features.cooking.caraway.CarawayBlocks;
import net.sevenstars.middleearth.features.cooking.caraway.CarawayItems;
import net.sevenstars.middleearth.features.cooking.herb.Herb;
import net.sevenstars.middleearth.features.cooking.herb.HerbBlocks;
import net.sevenstars.middleearth.features.cooking.herb.HerbItems;
import net.sevenstars.middleearth.features.cooking.lembas.LembasBlocks;
import net.sevenstars.middleearth.features.cooking.lembas.LembasItems;
import net.sevenstars.middleearth.features.cooking.plantation.PlantationBlocks;
import net.sevenstars.middleearth.features.cooking.plantation.PlantationItems;
import net.sevenstars.middleearth.features.dishes.DishIngredients;
import net.sevenstars.middleearth.features.drinks.DrinkIngredients;
import net.sevenstars.middleearth.features.farming.stake.StakedCrops;
import net.sevenstars.middleearth.features.wildlife.EastPlants;
import net.sevenstars.middleearth.item.FoodItemsME;
import net.sevenstars.middleearth.item.ResourceItemsME;
import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.loot.condition.BlockStatePropertyLootCondition;
import net.minecraft.predicate.StatePredicate;

import java.util.ArrayList;
import java.util.List;

public class CropDrops {
    // a sown crop gone wild seeds more readily than the old field crops; wild beans and hops drop seeds a third of the time
    private static final float DEFAULT_SEED_CHANCE = 0.125F, SOWN_SEED_CHANCE = 0.25F, WILD_VINE_SEED_CHANCE = 0.33F;

    public static List<CropDrop> crops = new ArrayList<>() {
        {
            add(new CropDrop(BlockStatePropertyLootCondition.builder(FarmingBlocks.TOMATO_CROP).properties(StatePredicate.Builder.create().exactMatch(TomatoCropBlock.AGE, 3)),
                    FarmingBlocks.TOMATO_CROP, FoodItemsME.TOMATO, FarmingItems.TOMATO_SEEDS));
            add(new CropDrop(BlockStatePropertyLootCondition.builder(FarmingBlocks.BELL_PEPPER_CROP).properties(StatePredicate.Builder.create().exactMatch(BellpepperCropBlock.AGE, 4)),
                    FarmingBlocks.BELL_PEPPER_CROP, FoodItemsME.BELL_PEPPER, FarmingItems.BELL_PEPPER_SEEDS));
            add(new CropDrop(BlockStatePropertyLootCondition.builder(FarmingBlocks.CUCUMBER_CROP).properties(StatePredicate.Builder.create().exactMatch(CucumberCropBlock.AGE, 3)),
                    FarmingBlocks.CUCUMBER_CROP, FoodItemsME.CUCUMBER, FarmingItems.CUCUMBER_SEEDS));
            add(new CropDrop(BlockStatePropertyLootCondition.builder(FarmingBlocks.FLAX_CROP).properties(StatePredicate.Builder.create().exactMatch(FlaxCropBlock.AGE, 3)),
                    FarmingBlocks.FLAX_CROP, ResourceItemsME.FLAX, FarmingItems.FLAX_SEEDS));
            add(new CropDrop(BlockStatePropertyLootCondition.builder(FarmingBlocks.GARLIC_CROP).properties(StatePredicate.Builder.create().exactMatch(GarlicCropBlock.AGE, 3)),
                    FarmingBlocks.GARLIC_CROP, FarmingItems.GARLIC, FarmingItems.GARLIC));
            add(new CropDrop(BlockStatePropertyLootCondition.builder(FarmingBlocks.LEEK_CROP).properties(StatePredicate.Builder.create().exactMatch(LeekCropBlock.AGE, 3)),
                    FarmingBlocks.LEEK_CROP, FarmingItems.LEEK, FarmingItems.LEEK));
            add(new CropDrop(BlockStatePropertyLootCondition.builder(FarmingBlocks.LETTUCE_CROP).properties(StatePredicate.Builder.create().exactMatch(LettuceCropBlock.AGE, 3)),
                    FarmingBlocks.LETTUCE_CROP, FoodItemsME.LETTUCE, FarmingItems.LETTUCE_SEEDS));
            add(new CropDrop(BlockStatePropertyLootCondition.builder(FarmingBlocks.ONION_CROP).properties(StatePredicate.Builder.create().exactMatch(OnionCropBlock.AGE, 3)),
                    FarmingBlocks.ONION_CROP, FarmingItems.ONION, FarmingItems.ONION));
            add(new CropDrop(BlockStatePropertyLootCondition.builder(FarmingBlocks.PIPEWEED_CROP).properties(StatePredicate.Builder.create().exactMatch(PipeweedCropBlock.AGE, 3)),
                    FarmingBlocks.PIPEWEED_CROP, ResourceItemsME.PIPEWEED, FarmingItems.PIPEWEED_SEEDS));
        }
    };

    public static List<CropDrop> wild_crops = new ArrayList<>() {
        {
            add(new CropDrop(null, NatureBlockRegistryME.WILD_PIPEWEED, ResourceItemsME.PIPEWEED, FarmingItems.PIPEWEED_SEEDS));
            add(new CropDrop(null, NatureBlockRegistryME.WILD_FLAX, ResourceItemsME.FLAX, FarmingItems.FLAX_SEEDS));
            add(new CropDrop(null, NatureBlockRegistryME.WILD_TOMATO, FoodItemsME.TOMATO, FarmingItems.TOMATO_SEEDS));
            add(new CropDrop(null, NatureBlockRegistryME.WILD_BELL_PEPPER, FoodItemsME.BELL_PEPPER, FarmingItems.BELL_PEPPER_SEEDS));
            add(new CropDrop(null, NatureBlockRegistryME.WILD_CUCUMBER, FoodItemsME.CUCUMBER, FarmingItems.CUCUMBER_SEEDS));
            add(new CropDrop(null, NatureBlockRegistryME.WILD_LEEK, FarmingItems.LEEK, FarmingItems.LEEK));
            add(new CropDrop(null, NatureBlockRegistryME.WILD_LETTUCE, FoodItemsME.LETTUCE, FarmingItems.LETTUCE_SEEDS));
            add(new CropDrop(null, NatureBlockRegistryME.WILD_GARLIC, FarmingItems.GARLIC, FarmingItems.GARLIC));
            add(new CropDrop(null, NatureBlockRegistryME.WILD_ONION, FarmingItems.ONION, FarmingItems.ONION));
            add(new CropDrop(null, NatureBlockRegistryME.WILD_POTATO, Items.POTATO, Items.POTATO));
            add(new CropDrop(null, NatureBlockRegistryME.WILD_CARROT, Items.CARROT, Items.CARROT));
            add(new CropDrop(null, NatureBlockRegistryME.WILD_BEETROOT, Items.BEETROOT, Items.BEETROOT_SEEDS));
            for (Herb herb : HerbBlocks.WILD.keySet()) {
                add(new CropDrop(HerbBlocks.WILD.get(herb), HerbItems.FRESH.get(herb), HerbItems.SEEDS.get(herb), SOWN_SEED_CHANCE, 1));
            }
            add(new CropDrop(BarleyBlocks.WILD_BARLEY, BarleyItems.BARLEY, BarleyItems.BARLEY_SEEDS, SOWN_SEED_CHANCE, 1));
            add(new CropDrop(LembasBlocks.WILD_LEMBAS_GRAIN, LembasItems.LEMBAS_GRAIN, LembasItems.LEMBAS_GRAIN_SEEDS, SOWN_SEED_CHANCE, 1));
            add(new CropDrop(CookingBlocks.WILD_GINGER, CookingItems.GINGER, CookingItems.GINGER, DEFAULT_SEED_CHANCE, 1));
            add(new CropDrop(DrinkIngredients.WILD_CARDAMOM, DrinkIngredients.CARDAMOM_PODS, null, null, 1));
            add(new CropDrop(DrinkIngredients.WILD_MILLET, DrinkIngredients.MILLET, null, null, 1));
            add(new CropDrop(DishIngredients.WILD_OATS, DishIngredients.OATS, null, null, 1));
            add(new CropDrop(CarawayBlocks.WILD_CARAWAY, CarawayItems.CARAWAY_SEEDS, null, null, 2));
        }
    };

    /** A berry bush: two to three when ripe, one to two half-ripe, and for some a chance of seeds when ripe. */
    public record BushDrop(Block bush, Item ripe, Item halfRipe, Item seeds, float seedChance) {
        public BushDrop(Block bush, Item ripe, Item halfRipe) {
            this(bush, ripe, halfRipe, null, 0);
        }
    }

    public static final List<BushDrop> BUSHES = List.of(
            new BushDrop(BerryBlocks.BLACKBERRY_BUSH, BerryItems.BLACKBERRIES, BerryItems.BLACKBERRIES),
            new BushDrop(BerryBlocks.BLUEBERRY_BUSH, BerryItems.BLUEBERRIES, BerryItems.BLUEBERRIES),
            new BushDrop(BerryBlocks.RASPBERRY_BUSH, BerryItems.RASPBERRIES, BerryItems.RASPBERRIES),
            new BushDrop(PlantationBlocks.COFFEE_BUSH, PlantationItems.COFFEE_BERRIES, PlantationItems.COFFEE_BERRIES),
            new BushDrop(PlantationBlocks.TEA_BUSH, PlantationItems.FRESH_TEA_LEAVES, PlantationItems.FRESH_TEA_LEAVES),
            new BushDrop(EastPlants.DOG_ROSE_BUSH, EastPlants.ROSE_HIPS, EastPlants.ROSE_HIPS),
            new BushDrop(EastPlants.SEA_BUCKTHORN_BUSH, EastPlants.SEA_BUCKTHORN_BERRIES, EastPlants.SEA_BUCKTHORN_BERRIES),
            new BushDrop(DrinkIngredients.ELDER_BUSH, DrinkIngredients.ELDERBERRIES, DrinkIngredients.ELDERFLOWERS),
            new BushDrop(BrewBlocks.RED_GRAPE_BUSH, BrewItems.RED_GRAPES, BrewItems.RED_GRAPES),
            new BushDrop(BrewBlocks.WHITE_GRAPE_BUSH, BrewItems.WHITE_GRAPES, BrewItems.WHITE_GRAPES),
            new BushDrop(StakedCrops.WILD_BEANS, StakedCrops.GREEN_BEANS, StakedCrops.GREEN_BEANS, StakedCrops.BEAN_SEEDS, WILD_VINE_SEED_CHANCE),
            new BushDrop(StakedCrops.WILD_HOPS, StakedCrops.HOPS, StakedCrops.HOPS, StakedCrops.HOP_SEEDS, WILD_VINE_SEED_CHANCE));

    /** A crop that gives its produce only when ripe and its seeds either way; a produceMax above 1 gives one to that many. */
    public record RipeCropDrop(Block crop, Item produce, int produceMax, Item seeds, int ripeAge) {}

    public static final List<RipeCropDrop> RIPE_CROPS = ripeCrops();

    /** A crop that is its own seed: one always, more with fortune when ripe. */
    public record RootCropDrop(Block crop, Item produce, int ripeAge) {}

    public static final List<RootCropDrop> ROOT_CROPS = List.of(
            new RootCropDrop(CarawayBlocks.CARAWAY_CROP, CarawayItems.CARAWAY_SEEDS, 3),
            new RootCropDrop(DrinkIngredients.CARDAMOM_CROP, DrinkIngredients.CARDAMOM_PODS, 3),
            new RootCropDrop(DrinkIngredients.MILLET_CROP, DrinkIngredients.MILLET, 3),
            new RootCropDrop(DishIngredients.OATS_CROP, DishIngredients.OATS, 3),
            new RootCropDrop(CookingBlocks.GINGER_CROP, CookingItems.GINGER, 7));

    /** A crop grown up a stake: the stake always comes back, and seeds and produce when ripe. */
    public record StakedDrop(Block crop, Item seeds, Item produce, int produceMin, int produceMax) {}

    public static final List<StakedDrop> STAKED = List.of(
            new StakedDrop(StakedCrops.HOP_VINE, StakedCrops.HOP_SEEDS, StakedCrops.HOPS, 2, 4),
            new StakedDrop(StakedCrops.RED_GRAPE_VINE, StakedCrops.RED_GRAPE_SEEDS, BrewItems.RED_GRAPES, 2, 4),
            new StakedDrop(StakedCrops.WHITE_GRAPE_VINE, StakedCrops.WHITE_GRAPE_SEEDS, BrewItems.WHITE_GRAPES, 2, 4),
            new StakedDrop(StakedCrops.STAKED_BEANS, StakedCrops.BEAN_SEEDS, StakedCrops.GREEN_BEANS, 2, 4),
            new StakedDrop(StakedCrops.STAKED_CUCUMBERS, FarmingItems.CUCUMBER_SEEDS, FoodItemsME.CUCUMBER, 1, 2),
            new StakedDrop(StakedCrops.STAKED_TOMATOES, FarmingItems.TOMATO_SEEDS, FoodItemsME.TOMATO, 1, 3));

    private static List<RipeCropDrop> ripeCrops() {
        List<RipeCropDrop> list = new ArrayList<>();
        for (Herb herb : HerbBlocks.CROPS.keySet()) {
            list.add(new RipeCropDrop(HerbBlocks.CROPS.get(herb), HerbItems.FRESH.get(herb), 3, HerbItems.SEEDS.get(herb), 3));
        }
        list.add(new RipeCropDrop(BarleyBlocks.BARLEY_CROP, BarleyItems.BARLEY, 1, BarleyItems.BARLEY_SEEDS, 7));
        list.add(new RipeCropDrop(LembasBlocks.LEMBAS_GRAIN_CROP, LembasItems.LEMBAS_GRAIN, 1, LembasItems.LEMBAS_GRAIN_SEEDS, 7));
        return List.copyOf(list);
    }

    public static class CropDrop {
        public BlockStatePropertyLootCondition.Builder builder;
        public Block crop_block;
        public Item fruit;
        public Item seeds;
        /** Wild plants only: the chance of seeds when broken without shears, or null for none. */
        public Float seedChance = DEFAULT_SEED_CHANCE;
        /** Wild plants only: above 1, the produce comes one to this many. */
        public int fruitMax = 1;

        public CropDrop(BlockStatePropertyLootCondition.Builder builder, Block block, Item fruit, Item seeds) {
            this.builder = builder;
            this.crop_block = block;
            this.fruit = fruit;
            this.seeds = seeds;
        }

        public CropDrop(Block wild, Item fruit, Item seeds, Float seedChance, int fruitMax) {
            this(null, wild, fruit, seeds);
            this.seedChance = seedChance;
            this.fruitMax = fruitMax;
        }
    }
}
