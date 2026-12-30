package net.sevenstars.middleearth.datageneration.content.models;

import net.minecraft.block.Block;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.client.data.BlockStateModelGenerator;
import net.minecraft.client.data.BlockStateVariantMap;
import net.minecraft.client.data.ItemModels;
import net.minecraft.client.data.Model;
import net.minecraft.client.data.TextureKey;
import net.minecraft.client.data.VariantsBlockModelDefinitionCreator;
import net.minecraft.client.render.item.model.SelectItemModel;
import net.minecraft.client.render.item.property.select.ItemBlockStateProperty;
import net.minecraft.client.render.model.json.WeightedVariant;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Direction;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.DecorativeBlockRegistryME;
import net.sevenstars.middleearth.block.special.statues.StatueBlock;
import net.sevenstars.middleearth.block.special.statues.StatueCondition;
import net.sevenstars.middleearth.item.DecorativeItemsME;

import java.util.ArrayList;
import java.util.List;

import static net.sevenstars.middleearth.datageneration.content.models.TemplateModels.FIRST_LAYER;
import static net.sevenstars.middleearth.datageneration.content.models.TemplateModels.SECOND_LAYER;

/**
 * Models for every statue's worn and weathered forms, and the Noldorin statue's blockstate and item definition. Each
 * statue has a hand-drawn model for every shape it takes (standing halves, beheaded halves, the broken stump); a finish
 * is that shape's model with another texture. Standing halves come in every mix of cracked, aged and mossy; beheaded and
 * broken ones only aged and mossy, since they are already worn past cracking.
 */
public final class StatueBlockModels {
    private static final String CRACKED = "_cracked";
    private static final String AGED = "_aged";
    private static final String MOSSY = "_mossy";
    private static final List<String> WORN_FINISHES = List.of(AGED, AGED + MOSSY, MOSSY);
    private static final List<String> STANDING_FINISHES = standingFinishes();

    private static final String TOP = "_top";
    private static final String BOTTOM = "_bottom";
    private static final String RUINED = "_ruined";
    private static final String BROKEN = "_broken";

    /** A statue, the slot its standing halves' template draws the texture in, and any standing shapes of its own. */
    private record Statue(Block block, TextureKey standingSlot, List<String> extraStandingShapes) {
    }

    private static final List<Statue> STATUES = List.of(
        new Statue(DecorativeBlockRegistryME.BASALT_STATUE, FIRST_LAYER, List.of()),
        new Statue(DecorativeBlockRegistryME.CALCITE_STATUE, SECOND_LAYER, List.of()),
        new Statue(DecorativeBlockRegistryME.DEEPSLATE_STATUE, FIRST_LAYER, List.of()),
        new Statue(DecorativeBlockRegistryME.DIORITE_STATUE, FIRST_LAYER, List.of("_flip_top", "_flip_bottom")),
        new Statue(DecorativeBlockRegistryME.GABBRO_STATUE, SECOND_LAYER, List.of("_top_tilted")),
        new Statue(DecorativeBlockRegistryME.GALONN_STATUE, FIRST_LAYER, List.of()),
        new Statue(DecorativeBlockRegistryME.KHAGALABAN_STATUE, SECOND_LAYER, List.of()),
        new Statue(DecorativeBlockRegistryME.NOLDORIN_STATUE, FIRST_LAYER, List.of()),
        new Statue(DecorativeBlockRegistryME.PUMICE_STATUE, SECOND_LAYER, List.of()),
        new Statue(DecorativeBlockRegistryME.TUFF_STATUE, FIRST_LAYER, List.of()),
        new Statue(DecorativeBlockRegistryME.ZIGILABAN_STATUE, FIRST_LAYER, List.of()));

    private StatueBlockModels() {
    }

    public static void register(BlockStateModelGenerator gen) {
        for (Statue statue : STATUES) finishes(gen, statue);
        // the other statues' blockstates and items are authored
        states(gen, DecorativeBlockRegistryME.NOLDORIN_STATUE);
        wornItem(gen, DecorativeItemsME.NOLDORIN_STATUE, path(DecorativeBlockRegistryME.NOLDORIN_STATUE));
    }

    private static void finishes(BlockStateModelGenerator gen, Statue statue) {
        String base = path(statue.block());
        List<String> standing = new ArrayList<>(List.of(TOP, BOTTOM));
        standing.addAll(statue.extraStandingShapes());
        for (String shape : standing) finishShape(gen, base + shape, statue.standingSlot(), base, STANDING_FINISHES);
        finishShape(gen, base + BROKEN, FIRST_LAYER, base + BROKEN, WORN_FINISHES);
        for (String half : List.of(TOP, BOTTOM)) finishShape(gen, base + RUINED + half, FIRST_LAYER, base + RUINED, WORN_FINISHES);
    }

    // each finish is the shape's model wearing the texture named by the prefix and the finish
    private static void finishShape(BlockStateModelGenerator gen, String shape, TextureKey slot, String texturePrefix, List<String> finishes) {
        Model model = TemplateModels.template(shape, slot, TextureKey.PARTICLE);
        for (String finish : finishes) {
            model.upload(blockId(shape + finish), TemplateModels.withParticle(slot, blockId(texturePrefix + finish)), gen.modelCollector);
        }
    }

    private static void states(BlockStateModelGenerator gen, Block statue) {
        String base = path(statue);
        BlockStateVariantMap<WeightedVariant> models = BlockStateVariantMap.models(StatueBlock.AGED, StatueBlock.CONDITION, StatueBlock.HALF,
            StatueBlock.MOSSY).generate((aged, condition, half, mossy) -> BlockStateModelGenerator.createWeightedVariant(
                blockId(base + shape(condition, half) + finish(condition == StatueCondition.CRACKED, aged, mossy))));
        gen.blockStateCollector.accept(VariantsBlockModelDefinitionCreator.of(statue).with(models)
            .apply(TemplateModels.facingFrom(Direction.NORTH)));
    }

    // cracking only marks the standing halves; the broken stump is one block, so both halves name it
    private static String shape(StatueCondition condition, DoubleBlockHalf half) {
        boolean upper = half == DoubleBlockHalf.UPPER;
        return switch (condition) {
            case INTACT, CRACKED -> upper ? TOP : BOTTOM;
            case RUINED -> RUINED + (upper ? TOP : BOTTOM);
            case BROKEN -> BROKEN;
        };
    }

    private static String finish(boolean cracked, boolean aged, boolean mossy) {
        return (cracked ? CRACKED : "") + (aged ? AGED : "") + (mossy ? MOSSY : "");
    }

    private static List<String> standingFinishes() {
        List<String> finishes = new ArrayList<>(WORN_FINISHES);
        finishes.add(CRACKED);
        for (String worn : WORN_FINISHES) finishes.add(CRACKED + worn);
        return List.copyOf(finishes);
    }

    // a worn statue stack carries its condition as a block state and shows that condition's sprite
    private static void wornItem(BlockStateModelGenerator gen, Item statue, String base) {
        List<SelectItemModel.SwitchCase<String>> worn = new ArrayList<>();
        for (StatueCondition condition : StatueCondition.values()) {
            if (condition == StatueCondition.INTACT) continue;
            worn.add(ItemModels.switchCase(condition.asString(), ItemModels.basic(MiddleEarth.id("item/" + base + "_" + condition.asString()))));
        }
        gen.itemModelOutput.accept(statue, ItemModels.select(new ItemBlockStateProperty(StatueBlock.CONDITION.getName()),
            ItemModels.basic(MiddleEarth.id("item/" + base)), worn));
    }

    private static Identifier blockId(String path) {
        return MiddleEarth.id("block/" + path);
    }

    private static String path(Block block) {
        return Registries.BLOCK.getId(block).getPath();
    }
}
