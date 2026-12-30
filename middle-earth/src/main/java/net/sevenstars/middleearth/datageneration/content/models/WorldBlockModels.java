package net.sevenstars.middleearth.datageneration.content.models;

import net.minecraft.block.Block;
import net.minecraft.client.data.BlockStateModelGenerator;
import net.minecraft.client.data.BlockStateVariantMap;
import net.minecraft.client.data.ItemModels;
import net.minecraft.client.data.Model;
import net.minecraft.client.data.ModelIds;
import net.minecraft.client.data.Models;
import net.minecraft.client.data.TextureKey;
import net.minecraft.client.data.TextureMap;
import net.minecraft.client.data.TexturedModel;
import net.minecraft.client.data.VariantsBlockModelDefinitionCreator;
import net.minecraft.client.render.item.tint.GrassTintSource;
import net.minecraft.client.render.model.json.ModelVariant;
import net.minecraft.client.render.model.json.ModelVariantOperator;
import net.minecraft.client.render.model.json.WeightedVariant;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.state.property.Property;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.AxisRotation;
import net.minecraft.util.math.Direction;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.block.registration.NatureBlockRegistryME;
import net.sevenstars.middleearth.block.special.plants.WildHarvest;
import net.sevenstars.middleearth.block.special.ruintraps.RuinTrapBlocks;
import net.sevenstars.middleearth.datageneration.providers.models.BlockModelProvider;
import net.sevenstars.middleearth.features.cooking.CookingBlocks;
import net.sevenstars.middleearth.features.cooking.barley.BarleyBlocks;
import net.sevenstars.middleearth.features.cooking.berry.BerryBlocks;
import net.sevenstars.middleearth.features.cooking.brew.BrewBlocks;
import net.sevenstars.middleearth.features.cooking.caraway.CarawayBlocks;
import net.sevenstars.middleearth.features.cooking.herb.HerbBlocks;
import net.sevenstars.middleearth.features.cooking.lembas.LembasBlocks;
import net.sevenstars.middleearth.features.cooking.plantation.PlantationBlocks;
import net.sevenstars.middleearth.features.cooking.salt.SaltBlocks;
import net.sevenstars.middleearth.features.crystals.LuminousBlocks;
import net.sevenstars.middleearth.features.dishes.DishIngredients;
import net.sevenstars.middleearth.features.drinks.DrinkIngredients;
import net.sevenstars.middleearth.features.dunes.DuneBlocks;
import net.sevenstars.middleearth.features.farming.stake.StakedCrops;
import net.sevenstars.middleearth.features.wildlife.EastPlants;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

/**
 * Blockstates, block models and item models for the world's crops, bushes, wild plants and flowers, and for its
 * ground, dune stone and luminous crystal. Models on Middle-earth templates (the swaying crosses and the cross with a
 * separate flower layer) are declared here; every other shape is a vanilla one.
 */
public final class WorldBlockModels {
    private static final TextureKey FLOWERS = TextureKey.of("flowers");
    private static final Model TINTED_CROSS_FLOWERS = template("tinted_cross_flowers", TextureKey.CROSS, FLOWERS);
    private static final Model SWAY_CROSS_UPPER = template("sway_cross_upper", TextureKey.CROSS);
    private static final Model SWAY_TINTED_CROSS_LOWER = template("sway_tinted_cross_lower", TextureKey.CROSS);
    private static final Model SWAY_TINTED_CROSS = template("sway_tinted_cross", TextureKey.CROSS);

    private static final int[] FOUR_STAGES = {0, 1, 2, 3};
    private static final int[] EIGHT_STAGES = {0, 1, 2, 3, 4, 5, 6, 7};
    private static final int[] GINGER_STAGES = {0, 0, 1, 1, 2, 2, 2, 3};
    private static final String RIPE_STAGE = "_stage3";
    private static final int WORMWOOD_ITEM_TINT = 0xFFB3C1A2;

    private static final ModelVariantOperator X_90 = ModelVariantOperator.ROTATION_X.withValue(AxisRotation.R90);
    private static final ModelVariantOperator X_180 = ModelVariantOperator.ROTATION_X.withValue(AxisRotation.R180);
    private static final ModelVariantOperator Y_90 = ModelVariantOperator.ROTATION_Y.withValue(AxisRotation.R90);
    private static final ModelVariantOperator Y_180 = ModelVariantOperator.ROTATION_Y.withValue(AxisRotation.R180);
    private static final ModelVariantOperator Y_270 = ModelVariantOperator.ROTATION_Y.withValue(AxisRotation.R270);

    private WorldBlockModels() {
    }

    public static void register(BlockStateModelGenerator gen, BlockModelProvider provider) {
        crops(gen);
        bushes(gen);
        wildPlants(gen, provider);
        flowers(gen);
        ground(gen);
        crystals(gen);
    }

    private static void crops(BlockStateModelGenerator gen) {
        for (Block crop : HerbBlocks.CROPS.values()) crop(gen, crop, path(crop), FOUR_STAGES);
        for (Block crop : new Block[]{DrinkIngredients.CARDAMOM_CROP, DrinkIngredients.MILLET_CROP, DishIngredients.OATS_CROP}) {
            crop(gen, crop, path(crop), FOUR_STAGES);
        }
        crop(gen, CarawayBlocks.CARAWAY_CROP, "caraway", FOUR_STAGES);
        crop(gen, CookingBlocks.GINGER_CROP, path(CookingBlocks.GINGER_CROP), GINGER_STAGES);
        crop(gen, BarleyBlocks.BARLEY_CROP, "barley", EIGHT_STAGES);
        crop(gen, LembasBlocks.LEMBAS_GRAIN_CROP, "lembas_grain", EIGHT_STAGES);
    }

    // stage models are named after the base, so a crop whose block id differs from its textures keeps their names
    private static void crop(BlockStateModelGenerator gen, Block crop, String base, int[] stages) {
        Map<Integer, WeightedVariant> uploaded = new HashMap<>();
        BlockStateVariantMap.SingleProperty<WeightedVariant, Integer> ages = BlockStateVariantMap.models(age(crop, stages.length));
        for (int age = 0; age < stages.length; age++) {
            ages.register(age, uploaded.computeIfAbsent(stages[age], stage -> {
                Identifier model = MiddleEarth.id("block/" + base + "_stage" + stage);
                return BlockStateModelGenerator.createWeightedVariant(Models.CROP.upload(model, TextureMap.crop(model), gen.modelCollector));
            }));
        }
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(crop).with(ages));
        plantedItem(gen, crop);
    }

    private static void bushes(BlockStateModelGenerator gen) {
        for (Block bush : new Block[]{BerryBlocks.BLACKBERRY_BUSH, BerryBlocks.BLUEBERRY_BUSH, BerryBlocks.RASPBERRY_BUSH,
            PlantationBlocks.COFFEE_BUSH, PlantationBlocks.TEA_BUSH, DrinkIngredients.ELDER_BUSH}) {
            stagedCross(gen, bush, Models.CROSS, TextureMap::cross);
            plantedItem(gen, bush);
        }
        stagedCross(gen, NatureBlockRegistryME.NIGHTSHADE, Models.CROSS, TextureMap::cross);
        plantedItem(gen, NatureBlockRegistryME.NIGHTSHADE);
        for (Block bush : new Block[]{BrewBlocks.RED_GRAPE_BUSH, BrewBlocks.WHITE_GRAPE_BUSH, StakedCrops.WILD_BEANS, StakedCrops.WILD_HOPS}) {
            stagedCross(gen, bush, Models.CROSS, TextureMap::cross);
            gen.registerItemModel(bush, RIPE_STAGE);
        }
        for (Block bush : new Block[]{EastPlants.DOG_ROSE_BUSH, EastPlants.SEA_BUCKTHORN_BUSH}) {
            stagedCross(gen, bush, TINTED_CROSS_FLOWERS, WorldBlockModels::crossWithFlowers);
            plantedItem(gen, bush);
        }
    }

    private static void stagedCross(BlockStateModelGenerator gen, Block bush, Model model, Function<Identifier, TextureMap> textures) {
        IntProperty age = age(bush, FOUR_STAGES.length);
        BlockStateVariantMap.SingleProperty<WeightedVariant, Integer> ages = BlockStateVariantMap.models(age);
        for (int stage : age.getValues()) {
            ages.register(stage, BlockStateModelGenerator.createWeightedVariant(
                gen.createSubModel(bush, "_stage" + stage, model, textures)));
        }
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(bush).with(ages));
    }

    private static void wildPlants(BlockStateModelGenerator gen, BlockModelProvider provider) {
        for (Block plant : new Block[]{BarleyBlocks.WILD_BARLEY, CarawayBlocks.WILD_CARAWAY, LembasBlocks.WILD_LEMBAS_GRAIN}) {
            gen.registerTintableCross(plant, BlockStateModelGenerator.CrossType.NOT_TINTED);
        }
        for (Block herb : HerbBlocks.WILD.values()) provider.registerPickableCross(gen, herb);
        for (Block plant : new Block[]{DrinkIngredients.WILD_CARDAMOM, DrinkIngredients.WILD_MILLET, DishIngredients.WILD_OATS}) {
            provider.registerPickableCross(gen, plant);
        }
        // wild ginger wears the ripe crop's texture
        Identifier ripeGinger = MiddleEarth.id("block/" + path(CookingBlocks.GINGER_CROP) + RIPE_STAGE);
        singleton(gen, CookingBlocks.WILD_GINGER, Models.CROSS.upload(CookingBlocks.WILD_GINGER, TextureMap.cross(ripeGinger), gen.modelCollector));
        gen.registerItemModel(CookingBlocks.WILD_GINGER.asItem(), Models.GENERATED.upload(itemModel(CookingBlocks.WILD_GINGER),
            TextureMap.layer0(ripeGinger), gen.modelCollector));
        pickableFlowers(gen, EastPlants.SAMPHIRE);
    }

    private static void pickableFlowers(BlockStateModelGenerator gen, Block plant) {
        WeightedVariant full = BlockStateModelGenerator.createWeightedVariant(TINTED_CROSS_FLOWERS.upload(plant, "",
            flowerTextures(TextureMap.getSubId(plant, ""), TextureMap.getSubId(plant, "_flowers")), gen.modelCollector));
        WeightedVariant picked = BlockStateModelGenerator.createWeightedVariant(TINTED_CROSS_FLOWERS.upload(plant, "_picked",
            flowerTextures(TextureMap.getSubId(plant, "_picked"), TextureMap.getSubId(plant, "_flowers_picked")), gen.modelCollector));
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(plant).with(
            BlockStateVariantMap.models(WildHarvest.PICKED).register(false, full).register(true, picked)));
        flowerItem(gen, plant, "");
    }

    private static void flowers(BlockStateModelGenerator gen) {
        for (Block flower : new Block[]{EastPlants.FIREWEED, EastPlants.GLADDEN, EastPlants.MEADOWSWEET, EastPlants.PURPLE_LOOSESTRIFE,
            EastPlants.STEPPE_PEONY}) {
            Identifier top = TINTED_CROSS_FLOWERS.upload(flower, "_top",
                flowerTextures(TextureMap.getSubId(flower, "_top"), TextureMap.getSubId(flower, "_flowers")), gen.modelCollector);
            Identifier bottom = gen.createSubModel(flower, "_bottom", Models.TINTED_CROSS, TextureMap::cross);
            gen.registerDoubleBlock(flower, BlockStateModelGenerator.createWeightedVariant(top), BlockStateModelGenerator.createWeightedVariant(bottom));
            flowerItem(gen, flower, "_top");
        }
        for (Block flower : new Block[]{EastPlants.PASQUE_FLOWER, EastPlants.RED_STEPPE_TULIP, EastPlants.YELLOW_STEPPE_TULIP}) {
            singleton(gen, flower, TINTED_CROSS_FLOWERS.upload(flower, crossWithFlowers(TextureMap.getSubId(flower, "")), gen.modelCollector));
            flowerItem(gen, flower, "");
        }
        Block grass = EastPlants.FEATHER_GRASS;
        gen.registerDoubleBlock(grass,
            BlockStateModelGenerator.createWeightedVariant(gen.createSubModel(grass, "_top", SWAY_CROSS_UPPER, TextureMap::cross)),
            BlockStateModelGenerator.createWeightedVariant(gen.createSubModel(grass, "_bottom", SWAY_TINTED_CROSS_LOWER, TextureMap::cross)));
        gen.registerItemModel(grass, "_top");
        Block wormwood = EastPlants.WORMWOOD;
        singleton(gen, wormwood, SWAY_TINTED_CROSS.upload(wormwood, TextureMap.cross(wormwood), gen.modelCollector));
        gen.registerTintedItemModel(wormwood, gen.uploadBlockItemModel(wormwood.asItem(), wormwood), ItemModels.constantTintSource(WORMWOOD_ITEM_TINT));
    }

    // a two-layer item: the plant tinted like grass, its flowers untouched
    private static void flowerItem(BlockStateModelGenerator gen, Block flower, String plantSuffix) {
        Identifier model = Models.GENERATED_TWO_LAYERS.upload(itemModel(flower),
            TextureMap.layered(TextureMap.getSubId(flower, plantSuffix), TextureMap.getSubId(flower, "_flowers")), gen.modelCollector);
        gen.registerTintedItemModel(flower, model, new GrassTintSource());
    }

    private static void ground(BlockStateModelGenerator gen) {
        for (Block block : new Block[]{RuinTrapBlocks.DISTURBED_DIRT, RuinTrapBlocks.DISTURBED_GRAVEL, RuinTrapBlocks.DISTURBED_MUD,
            RuinTrapBlocks.DISTURBED_SAND, RuinTrapBlocks.DISTURBED_SILT, RuinTrapBlocks.ROTTEN_FLOOR, LuminousBlocks.LUMINOUS_IZHERABAN,
            DecorativeBlockRegistryME.NOLDORIN_MOSAIC, SaltBlocks.PINK_ROCK_SALT, SaltBlocks.WHITE_ROCK_SALT}) {
            gen.registerSimpleCubeAll(block);
        }
        gen.registerRandomHorizontalRotations(TexturedModel.CUBE_ALL, DuneBlocks.DUNE_SAND);
        // layered dune stone only turns end for end, so its strata stay level
        for (Block stone : new Block[]{DuneBlocks.DUNE_SAND_SLATE, DuneBlocks.DUNE_SANDSTONE, DuneBlocks.VARNISHED_DUNE_SANDSTONE}) {
            ModelVariant model = new ModelVariant(TexturedModel.CUBE_ALL.upload(stone, gen.modelCollector));
            gen.blockStateCollector.accept(BlockStateModelGenerator.createSingletonBlockState(stone,
                BlockStateModelGenerator.createWeightedVariant(model, model.with(Y_180))));
        }
        for (Block buried : new Block[]{RuinTrapBlocks.BURIED_DIRT, RuinTrapBlocks.BURIED_MUD, RuinTrapBlocks.BURIED_SILT}) buried(gen, buried);
        Identifier carpet = Models.CARPET.upload(NatureBlockRegistryME.GLOWMOSS_CARPET,
            TextureMap.wool(MiddleEarth.id("block/glowmoss_block")), gen.modelCollector);
        singleton(gen, NatureBlockRegistryME.GLOWMOSS_CARPET, carpet);
    }

    // vanilla's brushable helper also writes an item model, and buried ground has no item
    private static void buried(BlockStateModelGenerator gen, Block buried) {
        BlockStateVariantMap.SingleProperty<WeightedVariant, Integer> dusted = BlockStateVariantMap.models(Properties.DUSTED);
        for (int stage : Properties.DUSTED.getValues()) {
            String suffix = "_" + stage;
            dusted.register(stage, BlockStateModelGenerator.createWeightedVariant(
                Models.CUBE_ALL.upload(buried, suffix, TextureMap.all(TextureMap.getSubId(buried, suffix)), gen.modelCollector)));
        }
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(buried).with(dusted));
    }

    private static void crystals(BlockStateModelGenerator gen) {
        Identifier side = MiddleEarth.id("block/luminous_crystal");
        Identifier end = MiddleEarth.id("block/luminous_crystal_top");
        gen.registerAxisRotated(LuminousBlocks.LUMINOUS_CRYSTAL_BLOCK,
            TexturedModel.makeFactory(block -> TextureMap.sideEnd(side, end), Models.CUBE_COLUMN),
            TexturedModel.makeFactory(block -> TextureMap.sideEnd(side, end), Models.CUBE_COLUMN_HORIZONTAL));
        crystalBud(gen, LuminousBlocks.LUMINOUS_CRYSTAL_CLUSTER, TextureMap.getSubId(LuminousBlocks.LUMINOUS_CRYSTAL_CLUSTER, ""));
        crystalBud(gen, LuminousBlocks.MEDIUM_LUMINOUS_BUD, TextureMap.getSubId(LuminousBlocks.MEDIUM_LUMINOUS_BUD, ""));
        crystalBud(gen, LuminousBlocks.SMALL_LUMINOUS_BUD, TextureMap.getSubId(LuminousBlocks.SMALL_LUMINOUS_BUD, ""));
        crystalBud(gen, LuminousBlocks.LARGE_LUMINOUS_BUD, MiddleEarth.id("block/large_luminous_crystal_bud"));
    }

    // amethyst-style: a cross standing out from the face it grows on
    private static void crystalBud(BlockStateModelGenerator gen, Block bud, Identifier texture) {
        WeightedVariant up = BlockStateModelGenerator.createWeightedVariant(Models.CROSS.upload(bud, TextureMap.cross(texture), gen.modelCollector));
        WeightedVariant side = up.apply(X_90);
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(bud).with(BlockStateVariantMap.models(Properties.FACING)
            .register(Direction.UP, up).register(Direction.DOWN, up.apply(X_180)).register(Direction.NORTH, side)
            .register(Direction.EAST, side.apply(Y_90)).register(Direction.SOUTH, side.apply(Y_180)).register(Direction.WEST, side.apply(Y_270))));
        gen.registerItemModel(bud.asItem(), Models.GENERATED.upload(itemModel(bud), TextureMap.layer0(texture), gen.modelCollector));
    }

    /*
     * The seed or fruit that plants this block is its block item. Without its own item model here, datagen would give it a
     * default one pointing at the crop's block model, which does not exist.
     */
    private static void plantedItem(BlockStateModelGenerator gen, Block plant) {
        Item item = plant.asItem();
        if (item == Items.AIR) throw new IllegalStateException(path(plant) + " has no item that plants it");
        gen.registerItemModel(item);
    }

    private static TextureMap crossWithFlowers(Identifier cross) {
        return flowerTextures(cross, cross.withSuffixedPath("_flowers"));
    }

    private static TextureMap flowerTextures(Identifier cross, Identifier flowers) {
        return new TextureMap().put(TextureKey.CROSS, cross).put(FLOWERS, flowers);
    }

    private static void singleton(BlockStateModelGenerator gen, Block block, Identifier model) {
        gen.blockStateCollector.accept(BlockStateModelGenerator.createSingletonBlockState(block, BlockStateModelGenerator.createWeightedVariant(model)));
    }

    private static IntProperty age(Block block, int expectedAges) {
        Property<?> property = block.getStateManager().getProperty("age");
        if (!(property instanceof IntProperty age) || age.getValues().size() != expectedAges) {
            throw new IllegalStateException(path(block) + " needs an age property with " + expectedAges + " values");
        }
        return age;
    }

    private static Identifier itemModel(Block block) {
        return ModelIds.getItemModelId(block.asItem());
    }

    private static String path(Block block) {
        return Registries.BLOCK.getId(block).getPath();
    }

    private static Model template(String parent, TextureKey... keys) {
        return new Model(Optional.of(MiddleEarth.id("block/" + parent)), Optional.empty(), keys);
    }
}
