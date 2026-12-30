package net.sevenstars.middleearth.datageneration.content.models;

import net.minecraft.block.Block;
import net.minecraft.client.data.BlockStateModelGenerator;
import net.minecraft.client.data.BlockStateVariantMap;
import net.minecraft.client.data.ItemModels;
import net.minecraft.client.data.Model;
import net.minecraft.client.data.ModelIds;
import net.minecraft.client.data.MultipartBlockModelDefinitionCreator;
import net.minecraft.client.data.TextureKey;
import net.minecraft.client.data.TextureMap;
import net.minecraft.client.data.VariantsBlockModelDefinitionCreator;
import net.minecraft.client.render.item.model.SelectItemModel;
import net.minecraft.client.render.item.property.select.ItemBlockStateProperty;
import net.minecraft.client.render.model.json.ModelVariantOperator;
import net.minecraft.client.render.model.json.MultipartModelConditionBuilder;
import net.minecraft.client.render.model.json.WeightedVariant;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Properties;
import net.minecraft.state.property.Property;
import net.minecraft.util.Identifier;
import net.minecraft.util.StringIdentifiable;
import net.minecraft.util.math.AxisRotation;
import net.minecraft.util.math.Direction;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.block.special.refinery.RefineryCell;
import net.sevenstars.middleearth.block.special.refinery.RefineryHearthBlock;
import net.sevenstars.middleearth.block.special.refinery.RefineryPartBlock;
import net.sevenstars.middleearth.block.special.refinery.RefineryTheme;
import net.sevenstars.middleearth.features.cooking.CookingBlocks;
import net.sevenstars.middleearth.features.ruinworks.station.RuinBlock;
import net.sevenstars.middleearth.features.ruinworks.station.RuinStage;
import net.sevenstars.middleearth.features.ruinworks.station.RuinStations;
import net.sevenstars.middleearth.features.ruinworks.station.RuinedForgeBlock;
import net.sevenstars.middleearth.features.ruinworks.station.RuinedFoundryBlock;
import net.sevenstars.middleearth.features.smithing.SmithingBlocks;
import net.sevenstars.middleearth.features.smithing.SmithingItems;
import net.sevenstars.middleearth.features.smithing.block.QuenchingBarrelBlock;
import net.sevenstars.middleearth.features.smithing.block.SmithingStyle;
import net.sevenstars.middleearth.features.smithing.block.castingbench.BenchShape;
import net.sevenstars.middleearth.features.smithing.block.castingbench.BenchStone;
import net.sevenstars.middleearth.features.smithing.block.castingbench.CastingBenchBlock;
import net.sevenstars.middleearth.features.smithing.block.coalforge.CoalForgeBlock;
import net.sevenstars.middleearth.features.smithing.block.coalforge.ForgeStone;
import net.sevenstars.middleearth.features.smithing.block.crucible.CrucibleBlock;
import net.sevenstars.middleearth.features.smithing.block.crucible.CrucibleMould;
import net.sevenstars.middleearth.features.smithing.block.crucible.CruciblePart;
import net.sevenstars.middleearth.features.smithing.block.crucible.CruciblePieceBlock;
import net.sevenstars.middleearth.features.smithing.block.forge.ForgeBlock;
import net.sevenstars.middleearth.features.smithing.block.largeforge.LargeForgeBlock;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * Blockstates, generated block models and item definitions for the smithing blocks: the coal forge and Casting Bench
 * in every stone they can be built of, the racial forges and foundries with the foundry's moving pieces, the Large
 * Forge, the refinery, the quenching barrel, the hearth grille and the ruined stations. The per-stone models fill a
 * Middle-earth template with the stone block's own texture; every other model named here is authored.
 */
public final class SmithingBlockModels {
    private static final TextureKey STONE = TextureKey.of("stone");
    private static final String COAL_FORGE_DIR = "block/coal_forge/";
    private static final String CASTING_BENCH_DIR = "block/casting_bench/";
    private static final String CRUCIBLE_DIR = "block/crucible/";
    private static final String REFINERY_DIR = "block/refinery/";
    private static final String TEMPLATE_PREFIX = "template_";
    private static final List<String> COAL_FORGE_PARTS = List.of("body", "corner", "corner_end", "filler", "item", "wall");
    private static final String BENCH_RIM = "rim";
    private static final String BENCH_BODY = "body";
    private static final String STONE_ITEM = "item";
    private static final String LIT_SUFFIX = "_on";
    private static final String UNLIT_SUFFIX = "_unlit";
    // the Large Forge's other cells draw nothing but still need a particle texture
    private static final Model PARTICLE_ONLY = new Model(Optional.empty(), Optional.empty(), TextureKey.PARTICLE);
    private static final ModelVariantOperator UV_LOCK = ModelVariantOperator.UV_LOCK.withValue(true);

    private static final CoalForgeBlock.Fire[] SOOTY = {CoalForgeBlock.Fire.EMPTY, CoalForgeBlock.Fire.COAL};
    private static final CoalForgeBlock.Fire[] BURNING = {CoalForgeBlock.Fire.COAL, CoalForgeBlock.Fire.LIT};
    private static final CoalForgeBlock.Fire[] LIT = {CoalForgeBlock.Fire.LIT};
    private static final CoalForgeBlock.Fire[] EMPTY = {CoalForgeBlock.Fire.EMPTY};

    private SmithingBlockModels() {
    }

    public static void register(BlockStateModelGenerator gen) {
        coalForge(gen);
        castingBench(gen);
        forges(gen);
        foundries(gen);
        largeForge(gen);
        refinery(gen);
        quenchingBarrel(gen);
        hearthGrille(gen);
        ruins(gen);
        itemDefinitions(gen);
    }

    private static void coalForge(BlockStateModelGenerator gen) {
        MultipartBlockModelDefinitionCreator forge = MultipartBlockModelDefinitionCreator.create(SmithingBlocks.COAL_FORGE);
        for (ForgeStone stone : ForgeStone.values()) {
            for (String part : COAL_FORGE_PARTS) uploadStoneModel(gen, COAL_FORGE_DIR, stone, stone.id(), part);
            forgeStone(forge, stone);
        }
        forge.with(fire(BURNING), variant(coalForgeModel("coals")))
            .with(fire(LIT), variant(coalForgeModel("coals_glow")))
            .with(fire(EMPTY), variant(coalForgeModel("floor_soot")));
        for (Direction side : Direction.Type.HORIZONTAL) forgeFireSide(forge, side);
        gen.blockStateCollector.accept(forge);
    }

    // each side stands a corner post and a wall; on the side a long forge joins, an end post and a filler instead
    private static void forgeStone(MultipartBlockModelDefinitionCreator forge, ForgeStone stone) {
        forge.with(forgeStoneIs(stone), variant(stoneModel(COAL_FORGE_DIR, stone, "body")));
        for (Direction side : Direction.Type.HORIZONTAL) {
            CoalForgeBlock.Side joined = CoalForgeBlock.Side.of(side);
            CoalForgeBlock.Side[] open = sidesExcept(joined);
            forge.with(anyOf(forgeStoneIs(stone), CoalForgeBlock.JOINED, open), turned(stoneModel(COAL_FORGE_DIR, stone, "corner"), side))
                .with(forgeStoneIs(stone).put(CoalForgeBlock.JOINED, joined), turned(stoneModel(COAL_FORGE_DIR, stone, "corner_end"), side))
                .with(anyOf(forgeStoneIs(stone), CoalForgeBlock.JOINED, open), turned(stoneModel(COAL_FORGE_DIR, stone, "wall"), side))
                .with(forgeStoneIs(stone).put(CoalForgeBlock.JOINED, joined), turned(stoneModel(COAL_FORGE_DIR, stone, "filler"), side));
        }
    }

    // soot or glow on the inner faces of one side, the strip of coals running into a joined forge, and the bellows' tuyere
    private static void forgeFireSide(MultipartBlockModelDefinitionCreator forge, Direction side) {
        CoalForgeBlock.Side joined = CoalForgeBlock.Side.of(side);
        CoalForgeBlock.Side[] open = sidesExcept(joined);
        forge.with(fireAndJoined(SOOTY, open), turned(coalForgeModel("wall_soot"), side))
            .with(fireAndJoined(LIT, open), turned(coalForgeModel("wall_lit"), side));
        forgeCorners(forge, side, SOOTY, "_soot");
        forgeCorners(forge, side, LIT, "_lit");
        CoalForgeBlock.Side[] only = {joined};
        forge.with(fireAndJoined(BURNING, only), turned(coalForgeModel("coals_strip"), side).apply(UV_LOCK))
            .with(fireAndJoined(EMPTY, only), turned(coalForgeModel("floor_soot_strip"), side).apply(UV_LOCK))
            .with(fireAndJoined(LIT, only), turned(coalForgeModel("coals_strip_glow"), side).apply(UV_LOCK))
            .with(BlockStateModelGenerator.createMultipartConditionBuilder().put(CoalForgeBlock.BELLOWS, joined),
                turned(coalForgeModel("bellows_hole"), side));
    }

    // a corner is shared with the side before it, so either join changes which corner face is drawn
    private static void forgeCorners(MultipartBlockModelDefinitionCreator forge, Direction side, CoalForgeBlock.Fire[] fire, String look) {
        CoalForgeBlock.Side joined = CoalForgeBlock.Side.of(side);
        CoalForgeBlock.Side before = CoalForgeBlock.Side.of(side.rotateYCounterclockwise());
        forge.with(fireAndJoined(fire, sidesExcept(joined, before)), turned(coalForgeModel("corner" + look), side))
            .with(fireAndJoined(fire, new CoalForgeBlock.Side[]{joined}), turned(coalForgeModel("corner_end" + look), side))
            .with(fireAndJoined(fire, new CoalForgeBlock.Side[]{before}), turned(coalForgeModel("corner_start" + look), side));
    }

    private static MultipartModelConditionBuilder forgeStoneIs(ForgeStone stone) {
        return BlockStateModelGenerator.createMultipartConditionBuilder().put(CoalForgeBlock.STONE, stone);
    }

    private static MultipartModelConditionBuilder fire(CoalForgeBlock.Fire[] fire) {
        return anyOf(BlockStateModelGenerator.createMultipartConditionBuilder(), CoalForgeBlock.FIRE, fire);
    }

    private static MultipartModelConditionBuilder fireAndJoined(CoalForgeBlock.Fire[] fire, CoalForgeBlock.Side[] joined) {
        return anyOf(fire(fire), CoalForgeBlock.JOINED, joined);
    }

    private static CoalForgeBlock.Side[] sidesExcept(CoalForgeBlock.Side... left) {
        List<CoalForgeBlock.Side> out = new ArrayList<>(Arrays.asList(CoalForgeBlock.Side.values()));
        out.removeAll(Arrays.asList(left));
        return out.toArray(new CoalForgeBlock.Side[0]);
    }

    private static Identifier coalForgeModel(String name) {
        return MiddleEarth.id(COAL_FORGE_DIR + name);
    }

    // each side of the top keeps its stone rim unless the bench is joined there; the bed shows the mould for the group's shape
    private static void castingBench(BlockStateModelGenerator gen) {
        MultipartBlockModelDefinitionCreator bench = MultipartBlockModelDefinitionCreator.create(SmithingBlocks.CASTING_BENCH);
        for (BenchStone stone : BenchStone.values()) {
            Identifier rim = uploadStoneModel(gen, CASTING_BENCH_DIR, stone, stone.id(), BENCH_RIM);
            bench.with(benchStoneIs(stone), variant(stoneModel(CASTING_BENCH_DIR, stone, BENCH_BODY)));
            for (Direction side : Direction.Type.HORIZONTAL) {
                BenchShape[] open = Arrays.stream(BenchShape.values()).filter(shape -> !shape.joined(side)).toArray(BenchShape[]::new);
                WeightedVariant turned = turned(rim, side);
                bench.with(anyOf(benchStoneIs(stone), CastingBenchBlock.SHAPE, open), side == Direction.NORTH ? turned : turned.apply(UV_LOCK));
            }
        }
        for (CrucibleMould mould : CrucibleMould.values()) {
            for (BenchShape shape : BenchShape.values()) {
                bench.with(BlockStateModelGenerator.createMultipartConditionBuilder().put(CastingBenchBlock.MOULD, mould)
                    .put(CastingBenchBlock.SHAPE, shape), variant(MiddleEarth.id(CASTING_BENCH_DIR + "bed/" + mould.asString() + "_" + shape.asString())));
            }
        }
        gen.blockStateCollector.accept(bench);
    }

    private static MultipartModelConditionBuilder benchStoneIs(BenchStone stone) {
        return BlockStateModelGenerator.createMultipartConditionBuilder().put(CastingBenchBlock.STONE, stone);
    }

    private static void forges(BlockStateModelGenerator gen) {
        forge(gen, SmithingBlocks.DWARVEN_FORGE, Direction.NORTH);
        forge(gen, SmithingBlocks.ELVEN_FORGE, Direction.NORTH);
        forge(gen, SmithingBlocks.ORCISH_FORGE, Direction.EAST);
    }

    private static void forge(BlockStateModelGenerator gen, Block forge, Direction front) {
        String dir = "block/" + path(forge) + "/";
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(forge).with(
            BlockStateVariantMap.models(ForgeBlock.FACING, ForgeBlock.LIT, ForgeBlock.PART).generate((facing, lit, part) ->
                turned(MiddleEarth.id(dir + part.asString() + (lit ? LIT_SUFFIX : "")), facing, front))));
    }

    private static void foundries(BlockStateModelGenerator gen) {
        foundry(gen, SmithingBlocks.FOUNDRY, SmithingStyle.STANDARD);
        foundry(gen, SmithingBlocks.DWARVEN_FOUNDRY, SmithingStyle.DWARVEN);
        foundry(gen, SmithingBlocks.ELVEN_FOUNDRY, SmithingStyle.ELVEN);
        foundry(gen, SmithingBlocks.ORCISH_FOUNDRY, SmithingStyle.ORCISH);
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(SmithingBlocks.FOUNDRY_PIECE).with(
            BlockStateVariantMap.models(CruciblePieceBlock.PIECE, CruciblePieceBlock.STYLE).generate((piece, style) ->
                variant(MiddleEarth.id(crucibleDir(style) + "piece_" + piece.asString())))));
    }

    // the mould only changes the bench; every other part shows one model whatever the mould
    private static void foundry(BlockStateModelGenerator gen, Block foundry, SmithingStyle style) {
        String dir = crucibleDir(style);
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(foundry).with(
            BlockStateVariantMap.models(CrucibleBlock.FACING, CrucibleBlock.MOULD, CrucibleBlock.PART).generate((facing, mould, part) -> {
                String model = part == CruciblePart.BENCH ? "bench_" + mould.asString() : part.asString();
                return turned(MiddleEarth.id(dir + model), facing, Direction.SOUTH);
            })));
    }

    private static String crucibleDir(SmithingStyle style) {
        return style == SmithingStyle.STANDARD ? CRUCIBLE_DIR : CRUCIBLE_DIR + style.asString() + "/";
    }

    // the anchor cell draws the whole forge; the others draw nothing
    private static void largeForge(BlockStateModelGenerator gen) {
        Block forge = SmithingBlocks.LARGE_FORGE;
        WeightedVariant cell = variant(PARTICLE_ONLY.upload(MiddleEarth.id("block/large_forge_cell"),
            TextureMap.particle(ownModel(forge, "")), gen.modelCollector));
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(forge).with(
            BlockStateVariantMap.models(LargeForgeBlock.CELL, Properties.HORIZONTAL_FACING, LargeForgeBlock.LIT).generate((index, facing, lit) ->
                index == LargeForgeBlock.ANCHOR ? turned(ownModel(forge, lit ? "_lit" : ""), facing, Direction.NORTH) : cell)));
    }

    private static void refinery(BlockStateModelGenerator gen) {
        refineryPart(gen, DecorativeBlockRegistryME.MORGUL_REFINERY_PART, RefineryTheme.BLACK_SPEECH);
        refineryPart(gen, DecorativeBlockRegistryME.KHAZAD_REFINERY_PART, RefineryTheme.KHUZDUL);
        refineryPart(gen, DecorativeBlockRegistryME.EDHEL_REFINERY_PART, RefineryTheme.SINDARIN);
        refineryPart(gen, DecorativeBlockRegistryME.EDAIN_REFINERY_PART, RefineryTheme.ADUNAIC);
        refineryHearth(gen);
    }

    // only the bars change when the refinery burns
    private static void refineryPart(BlockStateModelGenerator gen, Block block, RefineryTheme theme) {
        String dir = REFINERY_DIR + theme.asString() + "/";
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(block).with(
            BlockStateVariantMap.models(RefineryPartBlock.FACING, RefineryPartBlock.LIT, RefineryPartBlock.PART).generate((facing, lit, part) -> {
                String model = part == RefineryCell.BARS && !lit ? part.asString() + UNLIT_SUFFIX : part.asString();
                return turned(MiddleEarth.id(dir + model), facing, Direction.SOUTH);
            })));
    }

    // unformed, the hearth is its own block drawn facing north; formed, it is the theme's hearth, drawn facing south
    private static void refineryHearth(BlockStateModelGenerator gen) {
        Block hearth = DecorativeBlockRegistryME.REFINERY_HEARTH;
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(hearth).with(
            BlockStateVariantMap.models(RefineryHearthBlock.FACING, RefineryHearthBlock.FORMED, RefineryHearthBlock.THEME).generate((facing, formed, theme) ->
                formed ? turned(MiddleEarth.id(REFINERY_DIR + theme.asString() + "/hearth"), facing, Direction.SOUTH)
                    : turned(ownModel(hearth, ""), facing, Direction.NORTH))));
    }

    // the empty barrel, with the liquid's surface laid over it at its level
    private static void quenchingBarrel(BlockStateModelGenerator gen) {
        Block barrel = SmithingBlocks.QUENCHING_BARREL;
        MultipartBlockModelDefinitionCreator barrelState = MultipartBlockModelDefinitionCreator.create(barrel).with(variant(ownModel(barrel, "")));
        for (QuenchingBarrelBlock.Content content : QuenchingBarrelBlock.Content.values()) {
            if (content == QuenchingBarrelBlock.Content.EMPTY) continue;
            for (int level : QuenchingBarrelBlock.LEVEL.getValues()) {
                if (level == 0) continue;
                barrelState.with(BlockStateModelGenerator.createMultipartConditionBuilder().put(QuenchingBarrelBlock.CONTENT, content)
                    .put(QuenchingBarrelBlock.LEVEL, level), variant(ownModel(barrel, "_" + content.asString() + "_level" + level)));
            }
        }
        gen.blockStateCollector.accept(barrelState);
    }

    private static void hearthGrille(BlockStateModelGenerator gen) {
        Block grille = CookingBlocks.HEARTH_GRILLE;
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(grille).with(
            BlockStateVariantMap.models(CoalForgeBlock.JOINED).generate(joined -> joined == CoalForgeBlock.Side.NONE
                ? variant(ownModel(grille, "")) : turned(ownModel(grille, "_joined"), joined.side, Direction.NORTH))));
    }

    private static void ruins(BlockStateModelGenerator gen) {
        for (Block forge : new Block[]{RuinStations.RUINED_DWARVEN_FORGE, RuinStations.RUINED_ELVEN_FORGE}) {
            String dir = "block/" + path(forge) + "/";
            gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(forge).with(
                BlockStateVariantMap.models(RuinBlock.FACING, RuinBlock.STAGE, RuinedForgeBlock.UPPER).generate((facing, stage, upper) ->
                    turned(MiddleEarth.id(dir + stage.asString() + (upper ? "_top" : "_bottom")), facing, Direction.NORTH))));
        }
        for (Block anvil : new Block[]{RuinStations.RUINED_DWARVEN_TREATED_ANVIL, RuinStations.RUINED_ELVEN_TREATED_ANVIL}) {
            String dir = "block/" + path(anvil) + "/";
            gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(anvil).with(
                BlockStateVariantMap.models(RuinBlock.FACING, RuinBlock.STAGE).generate((facing, stage) ->
                    turned(MiddleEarth.id(dir + stage.asString() + "_anvil"), facing, Direction.NORTH))));
        }
        for (Block foundry : new Block[]{RuinStations.RUINED_DWARVEN_FOUNDRY, RuinStations.RUINED_ELVEN_FOUNDRY}) ruinedFoundry(gen, foundry);
    }

    // the hoist has no cracked model and shows its patched one at either stage
    private static void ruinedFoundry(BlockStateModelGenerator gen, Block foundry) {
        String dir = "block/" + path(foundry) + "/";
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(foundry).with(
            BlockStateVariantMap.models(RuinedFoundryBlock.CELL, RuinBlock.FACING, RuinBlock.STAGE).generate((cell, facing, stage) -> {
                boolean hoist = cell == RuinedFoundryBlock.Cell.HOIST_LOW || cell == RuinedFoundryBlock.Cell.HOIST_HIGH;
                RuinStage shown = hoist ? RuinStage.PATCHED : stage;
                return turned(MiddleEarth.id(dir + shown.asString() + "_" + cell.asString()), facing, Direction.SOUTH);
            })));
    }

    /*
     * Every block with a blockstate here that has a block item gets its item definition here too, so datagen does not
     * write its default one, which would name a block model these blocks do not have.
     */
    private static void itemDefinitions(BlockStateModelGenerator gen) {
        stoneItem(gen, SmithingItems.COAL_FORGE, CoalForgeBlock.STONE, COAL_FORGE_DIR, ForgeStone.values());
        stoneItem(gen, SmithingItems.CASTING_BENCH, CastingBenchBlock.STONE, CASTING_BENCH_DIR, BenchStone.values());
        for (Item item : new Item[]{SmithingItems.DWARVEN_FORGE, SmithingItems.ELVEN_FORGE, SmithingItems.ORCISH_FORGE, SmithingItems.FOUNDRY,
            SmithingItems.DWARVEN_FOUNDRY, SmithingItems.ELVEN_FOUNDRY, SmithingItems.ORCISH_FOUNDRY}) {
            gen.registerItemModel(item, ModelIds.getItemModelId(item));
        }
        gen.registerItemModel(SmithingItems.LARGE_FORGE, ModelIds.getBlockModelId(SmithingBlocks.LARGE_FORGE));
        gen.registerItemModel(SmithingItems.QUENCHING_BARREL, ModelIds.getBlockModelId(SmithingBlocks.QUENCHING_BARREL));
        Block hearth = DecorativeBlockRegistryME.REFINERY_HEARTH;
        gen.registerItemModel(item(hearth), ModelIds.getBlockModelId(hearth));
    }

    // the item shows the stone it was built of, read from its block state
    private static void stoneItem(BlockStateModelGenerator gen, Item item, Property<?> stone, String dir, StringIdentifiable[] stones) {
        List<SelectItemModel.SwitchCase<String>> cases = new ArrayList<>();
        for (StringIdentifiable value : stones) cases.add(ItemModels.switchCase(value.asString(), ItemModels.basic(stoneModel(dir, value, STONE_ITEM))));
        gen.itemModelOutput.accept(item, ItemModels.select(new ItemBlockStateProperty(stone.getName()),
            ItemModels.basic(stoneModel(dir, stones[0], STONE_ITEM)), cases));
    }

    private static Identifier uploadStoneModel(BlockStateModelGenerator gen, String dir, StringIdentifiable stone, Identifier stoneBlock, String part) {
        Model template = new Model(Optional.of(MiddleEarth.id(dir + TEMPLATE_PREFIX + part)), Optional.empty(), STONE);
        return template.upload(stoneModel(dir, stone, part), TextureMap.of(STONE, stoneBlock.withPrefixedPath("block/")), gen.modelCollector);
    }

    private static Identifier stoneModel(String dir, StringIdentifiable stone, String part) {
        return MiddleEarth.id(dir + stone.asString() + "/" + part);
    }

    @SafeVarargs
    private static <T extends Comparable<T>> MultipartModelConditionBuilder anyOf(MultipartModelConditionBuilder when, Property<T> property, T... values) {
        return when.put(property, values[0], Arrays.copyOfRange(values, 1, values.length));
    }

    private static WeightedVariant turned(Identifier model, Direction side) {
        return turned(model, side, Direction.NORTH);
    }

    // a model drawn facing front, turned to face facing
    private static WeightedVariant turned(Identifier model, Direction facing, Direction front) {
        WeightedVariant variant = variant(model);
        int turns = Math.floorMod(facing.getHorizontalQuarterTurns() - front.getHorizontalQuarterTurns(), 4);
        return turns == 0 ? variant : variant.apply(ModelVariantOperator.ROTATION_Y.withValue(AxisRotation.values()[turns]));
    }

    private static WeightedVariant variant(Identifier model) {
        return BlockStateModelGenerator.createWeightedVariant(model);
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
