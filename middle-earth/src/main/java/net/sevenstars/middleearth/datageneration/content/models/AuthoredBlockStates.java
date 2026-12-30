package net.sevenstars.middleearth.datageneration.content.models;

import net.minecraft.block.Block;
import net.minecraft.client.data.BlockStateModelGenerator;
import net.minecraft.client.data.BlockStateVariantMap;
import net.minecraft.client.data.ItemModels;
import net.minecraft.client.data.VariantsBlockModelDefinitionCreator;
import net.minecraft.client.render.item.model.ItemModel;
import net.minecraft.client.render.item.model.SelectItemModel;
import net.minecraft.client.render.item.property.select.DisplayContextProperty;
import net.minecraft.client.render.item.property.select.ItemBlockStateProperty;
import net.minecraft.client.render.model.json.ModelVariantOperator;
import net.minecraft.client.render.model.json.WeightedVariant;
import net.minecraft.item.Item;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.BooleanProperty;
import net.minecraft.state.property.IntProperty;
import net.minecraft.state.property.Properties;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.AxisRotation;
import net.minecraft.util.math.Direction;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.block.special.pots.MendedPotBlock;
import net.sevenstars.middleearth.block.special.ruintraps.CrackedCeilingBlock;
import net.sevenstars.middleearth.block.special.ruintraps.RuinTrapBlocks;
import net.sevenstars.middleearth.features.boardgames.BoardGames;
import net.sevenstars.middleearth.features.cooking.CookingBlocks;
import net.sevenstars.middleearth.features.cooking.bowl.Bowls;
import net.sevenstars.middleearth.features.cooking.brew.BrewBlocks;
import net.sevenstars.middleearth.features.crystals.LuminousBlocks;
import net.sevenstars.middleearth.features.drinks.DrinkIngredients;
import net.sevenstars.middleearth.features.farming.stake.StakedCropBlock;
import net.sevenstars.middleearth.features.farming.stake.StakedCrops;
import net.sevenstars.middleearth.features.instruments.Instruments;
import net.sevenstars.middleearth.features.ruinworks.BrokenVesselBlock;
import net.sevenstars.middleearth.features.ruinworks.Mending;
import net.sevenstars.middleearth.features.ruinworks.RuinWorks;
import net.sevenstars.middleearth.features.smithing.SmithingBlocks;
import net.sevenstars.middleearth.features.smithing.ithildin.IthildinInlay;
import net.sevenstars.middleearth.features.smithing.rack.SmithingRacks;
import net.sevenstars.middleearth.features.water.ice.RiverIceBlocks;

import java.util.ArrayList;
import java.util.List;

/**
 * Blockstates for blocks whose models are drawn by hand: the provider picks the model for each state and writes the
 * item definition, while the models themselves stay authored. Blocks with a block item and no definition here get
 * datagen's default, the block's own model.
 */
public final class AuthoredBlockStates {
    private static final List<ItemDisplayContext> INVENTORY_CONTEXTS = List.of(ItemDisplayContext.GUI, ItemDisplayContext.GROUND,
        ItemDisplayContext.FIXED);
    private static final int FIRST_STAGE = 1;

    private AuthoredBlockStates() {
    }

    public static void register(BlockStateModelGenerator gen) {
        singletons(gen);
        facing(gen);
        properties(gen);
    }

    private static void singletons(BlockStateModelGenerator gen) {
        for (Block block : new Block[]{DecorativeBlockRegistryME.BEAM_LIGHT, Bowls.SET_BOWL, BrewBlocks.SET_DRINKS, StakedCrops.CROP_STAKE,
            LuminousBlocks.CRYSTAL_BRAZIER, DrinkIngredients.BUTTER_CHURN, DecorativeBlockRegistryME.LIGHT_CONCENTRATOR}) {
            singleton(gen, block, ownModel(block, ""));
        }
        singleton(gen, CookingBlocks.ROASTING_SPIT_ROD, MiddleEarth.id("block/roasting_spit/rod"));
        singleton(gen, RiverIceBlocks.SHEET_ICE, Identifier.ofVanilla("block/ice"));
        singleton(gen, DecorativeBlockRegistryME.ORC_SKULL, Identifier.ofVanilla("block/skull"));
        singleton(gen, RuinTrapBlocks.WATER_CURRENT, Identifier.ofVanilla("block/water"));
        dusted(gen, RuinTrapBlocks.BURIED_GRAVEL, "block/suspicious_gravel_");
        dusted(gen, RuinTrapBlocks.BURIED_SAND, "block/suspicious_sand_");
        WeightedVariant ceiling = BlockStateModelGenerator.createWeightedVariant(ownModel(RuinTrapBlocks.CRACKED_CEILING, ""));
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(RuinTrapBlocks.CRACKED_CEILING).with(
            BlockStateVariantMap.models(CrackedCeilingBlock.KEYSTONE).register(false, ceiling).register(true, ceiling)));
        itemModel(gen, StakedCrops.CROP_STAKE);
        itemModel(gen, LuminousBlocks.CRYSTAL_BRAZIER);
    }

    // buried gravel and sand look like vanilla's suspicious blocks
    private static void dusted(BlockStateModelGenerator gen, Block buried, String vanillaPrefix) {
        BlockStateVariantMap.SingleProperty<WeightedVariant, Integer> dusted = BlockStateVariantMap.models(Properties.DUSTED);
        for (int stage : Properties.DUSTED.getValues()) {
            dusted.register(stage, BlockStateModelGenerator.createWeightedVariant(Identifier.ofVanilla(vanillaPrefix + stage)));
        }
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(buried).with(dusted));
    }

    private static void facing(BlockStateModelGenerator gen) {
        for (Block block : new Block[]{BrewBlocks.BIG_KEG, BrewBlocks.KEG, DecorativeBlockRegistryME.GEM_STUDY_BENCH,
            SmithingRacks.WEAPON_RACK, SmithingRacks.WEAPON_RACK_DOUBLE, SmithingBlocks.CRUCIBLE}) {
            facing(gen, block, ownModel(block, ""), Direction.NORTH);
        }
        for (Block vessel : new Block[]{RuinWorks.BURIAL_URN, RuinWorks.HOLLY_AMPHORA, RuinWorks.RATION_JAR}) {
            Identifier mended = MiddleEarth.id("block/mended_" + path(vessel));
            facing(gen, vessel, mended, Direction.NORTH);
            gen.registerItemModel(item(vessel), mended);
        }
        for (Block instrument : new Block[]{Instruments.DWARVEN_DRUM, Instruments.ELVEN_FLUTE, Instruments.ELVEN_HARP, Instruments.SIGNAL_HORN}) {
            facing(gen, instrument, ownModel(instrument, ""), Direction.NORTH);
            inventoryModel(gen, instrument, MiddleEarth.id("item/" + path(instrument) + "_inventory"), ownModel(instrument, ""));
        }
        facing(gen, BoardGames.KNUCKLEBONES, MiddleEarth.id("block/board_games/knucklebones"), Direction.SOUTH);
        itemModel(gen, BoardGames.KNUCKLEBONES);
        itemModel(gen, DecorativeBlockRegistryME.GEM_STUDY_BENCH);
        // the crucible is carried in hand as a separate model and shows the block itself in inventories
        inventoryModel(gen, SmithingBlocks.CRUCIBLE, ownModel(SmithingBlocks.CRUCIBLE, ""), MiddleEarth.id("item/crucible_carried"));
    }

    // one authored model turned to each horizontal facing, the model drawn facing front
    private static void facing(BlockStateModelGenerator gen, Block block, Identifier model, Direction front) {
        WeightedVariant variant = BlockStateModelGenerator.createWeightedVariant(model);
        BlockStateVariantMap.SingleProperty<WeightedVariant, Direction> facings = BlockStateVariantMap.models(Properties.HORIZONTAL_FACING);
        for (Direction facing : Direction.Type.HORIZONTAL) {
            int turns = Math.floorMod(facing.getHorizontalQuarterTurns() - front.getHorizontalQuarterTurns(), 4);
            facings.register(facing, turns == 0 ? variant
                : variant.apply(ModelVariantOperator.ROTATION_Y.withValue(AxisRotation.values()[turns])));
        }
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(block).with(facings));
    }

    private static void properties(BlockStateModelGenerator gen) {
        for (Block inlaid : IthildinInlay.INLAID.values()) {
            Identifier lit = ownModel(inlaid, "_lit");
            gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(inlaid).with(BlockStateVariantMap.models(IthildinInlay.InlaidBlock.LIT)
                .register(false, BlockStateModelGenerator.createWeightedVariant(ownModel(inlaid, "")))
                .register(true, BlockStateModelGenerator.createWeightedVariant(lit))));
            gen.registerItemModel(item(inlaid), lit);
        }
        for (BrokenVesselBlock broken : RuinWorks.BROKEN) brokenVessel(gen, broken);
        for (Block crop : new Block[]{StakedCrops.HOP_VINE, StakedCrops.RED_GRAPE_VINE, StakedCrops.WHITE_GRAPE_VINE, StakedCrops.STAKED_BEANS,
            StakedCrops.STAKED_CUCUMBERS, StakedCrops.STAKED_TOMATOES}) {
            stakedCrop(gen, crop);
        }
        noldorinVase(gen);
        for (Block chain : new Block[]{DecorativeBlockRegistryME.BRASS_CHAIN, DecorativeBlockRegistryME.BRASS_BROAD_CHAIN}) {
            gen.blockStateCollector.accept(BlockStateModelGenerator.createAxisRotatedBlockState(chain,
                BlockStateModelGenerator.createWeightedVariant(ownModel(chain, ""))));
            itemModel(gen, chain);
        }
    }

    // the stage drawn for a shard count is the one the block's shape uses, so model and hitbox agree
    private static void brokenVessel(BlockStateModelGenerator gen, BrokenVesselBlock broken) {
        IntProperty shards = BrokenVesselBlock.SHARDS;
        BlockStateVariantMap.SingleProperty<WeightedVariant, Integer> states = BlockStateVariantMap.models(shards);
        List<List<String>> byStage = new ArrayList<>();
        for (int held : shards.getValues()) {
            int stage = Mending.stage(held, broken.whole());
            states.register(held, BlockStateModelGenerator.createWeightedVariant(stageModel(broken, stage)));
            while (byStage.size() < stage) byStage.add(new ArrayList<>());
            byStage.get(stage - 1).add(String.valueOf(held));
        }
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(broken).with(states));
        List<SelectItemModel.SwitchCase<String>> cases = new ArrayList<>();
        for (int stage = FIRST_STAGE; stage <= byStage.size(); stage++) {
            cases.add(ItemModels.switchCase(byStage.get(stage - 1), ItemModels.basic(stageModel(broken, stage))));
        }
        gen.itemModelOutput.accept(item(broken), ItemModels.select(new ItemBlockStateProperty(shards.getName()),
            ItemModels.basic(stageModel(broken, FIRST_STAGE)), cases));
    }

    private static void stakedCrop(BlockStateModelGenerator gen, Block crop) {
        IntProperty age = StakedCropBlock.AGE;
        BlockStateVariantMap.SingleProperty<WeightedVariant, Integer> ages = BlockStateVariantMap.models(age);
        for (int stage : age.getValues()) ages.register(stage, BlockStateModelGenerator.createWeightedVariant(ownModel(crop, "_stage" + stage)));
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(crop).with(ages));
    }

    // the mended vase shows its mended model in hand; the broken one has its own item model
    private static void noldorinVase(BlockStateModelGenerator gen) {
        Block vase = DecorativeBlockRegistryME.NOLDORIN_VASE;
        BooleanProperty mended = MendedPotBlock.MENDED;
        Identifier mendedModel = MiddleEarth.id("block/mended_" + path(vase));
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(vase).with(BlockStateVariantMap.models(mended)
            .register(false, BlockStateModelGenerator.createWeightedVariant(ownModel(vase, "")))
            .register(true, BlockStateModelGenerator.createWeightedVariant(mendedModel))));
        gen.itemModelOutput.accept(item(vase), ItemModels.select(new ItemBlockStateProperty(mended.getName()),
            ItemModels.basic(MiddleEarth.id("item/" + path(vase))), ItemModels.switchCase(String.valueOf(true), ItemModels.basic(mendedModel))));
    }

    // inventories show one model, the hand and the world another
    private static void inventoryModel(BlockStateModelGenerator gen, Block block, Identifier inventory, Identifier elsewhere) {
        ItemModel.Unbaked model = ItemModels.select(new DisplayContextProperty(), ItemModels.basic(elsewhere),
            ItemModels.switchCase(INVENTORY_CONTEXTS, ItemModels.basic(inventory)));
        gen.itemModelOutput.accept(item(block), model);
    }

    // an item definition naming the authored item model of the same id
    private static void itemModel(BlockStateModelGenerator gen, Block block) {
        gen.registerItemModel(item(block), MiddleEarth.id("item/" + path(block)));
    }

    private static void singleton(BlockStateModelGenerator gen, Block block, Identifier model) {
        gen.blockStateCollector.accept(BlockStateModelGenerator.createSingletonBlockState(block, BlockStateModelGenerator.createWeightedVariant(model)));
    }

    private static Identifier stageModel(Block block, int stage) {
        return ownModel(block, "_stage" + stage);
    }

    private static Identifier ownModel(Block block, String suffix) {
        return MiddleEarth.id("block/" + path(block) + suffix);
    }

    private static Item item(Block block) {
        Item item = block.asItem();
        if (item == Items.AIR) throw new IllegalStateException(path(block) + " has no block item");
        return item;
    }

    private static String path(Block block) {
        return Registries.BLOCK.getId(block).getPath();
    }
}
