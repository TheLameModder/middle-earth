package net.sevenstars.middleearth.wheel.datagen;

import net.minecraft.block.Block;
import net.minecraft.item.Item;
import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.tag.TagKey;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.datageneration.content.tags.WorldBlockTagContent;
import net.sevenstars.middleearth.features.cooking.CookingBlocks;
import net.sevenstars.middleearth.features.cooking.brew.BrewBlocks;
import net.sevenstars.middleearth.features.smithing.SmithingBlocks;
import net.sevenstars.middleearth.features.storage.goods.GoodsTags;
import net.sevenstars.middleearth.item.ToolItemsME;
import net.sevenstars.middleearth.registries.DynamicRegistriesME;
import net.sevenstars.middleearth.wheel.CrosshairHud;

import java.util.List;
import java.util.Map;

/**
 * Datagen: the crosshair huds, the panels beside the crosshair for workstations and stores. Each names what it shows
 * for and its source, one of the ids registered in CrosshairHuds.
 */
public final class CrosshairHudContent {
    private static final String PART = "part";

    private CrosshairHudContent() {
    }

    public static void bootstrap(Registerable<CrosshairHud> context) {
        smithing(context);
        cooking(context);
        refinery(context);
        goods(context);
    }

    private static void smithing(Registerable<CrosshairHud> context) {
        blocks(context, "casting_bench", List.of(SmithingBlocks.CASTING_BENCH), "casting_bench");
        blocks(context, "crucible", List.of(SmithingBlocks.FOUNDRY, SmithingBlocks.DWARVEN_FOUNDRY, SmithingBlocks.ELVEN_FOUNDRY,
            SmithingBlocks.ORCISH_FOUNDRY), "foundry");
        blocks(context, "crucible_vessel", List.of(SmithingBlocks.CRUCIBLE), "crucible_vessel");
        blocks(context, "forge", List.of(SmithingBlocks.FORGE, SmithingBlocks.COAL_FORGE, SmithingBlocks.DWARVEN_FORGE,
            SmithingBlocks.ELVEN_FORGE, SmithingBlocks.ORCISH_FORGE, SmithingBlocks.LARGE_FORGE), "forge");
        blocks(context, "shaping_anvil", List.of(SmithingBlocks.STONE_ANVIL, SmithingBlocks.TREATED_ANVIL,
            SmithingBlocks.DWARVEN_TREATED_ANVIL, SmithingBlocks.ELVEN_TREATED_ANVIL, SmithingBlocks.ORCISH_TREATED_ANVIL),
            "shaping_anvil");
    }

    private static void cooking(Registerable<CrosshairHud> context) {
        blocks(context, "cooking_pot", List.of(CookingBlocks.CROCKPOT), "cooking_pot");
        blocks(context, "keg", List.of(BrewBlocks.KEG, BrewBlocks.BIG_KEG, BrewBlocks.BIG_KEG_PART), "keg");
        blocks(context, "roasting_spit", List.of(CookingBlocks.ROASTING_SPIT), "roasting_spit");
    }

    // one hud per part of a refinery; the pot's needs tongs in hand
    private static void refinery(Registerable<CrosshairHud> context) {
        part(context, "refinery_bellows", "bellows", List.of(), "refinery_bellows");
        part(context, "refinery_crucible", "pot", List.of(ToolItemsME.COPPER_SMITHING_TONGS, ToolItemsME.STEEL_SMITHING_TONGS),
            "refinery_pot");
        part(context, "refinery_kiln", "bars", List.of(), "refinery_kiln");
    }

    private static void goods(Registerable<CrosshairHud> context) {
        tag(context, "goods_boxes", GoodsTags.GOODS_BOXES);
        tag(context, "goods_pots", WorldBlockTagContent.GOODS_POTS);
    }

    private static void blocks(Registerable<CrosshairHud> context, String id, List<Block> blocks, String source) {
        register(context, id, new CrosshairHud(blocks, List.of(), Map.of(), List.of(), List.of(), 0,
            ActionWheelContent.call(source)));
    }

    private static void part(Registerable<CrosshairHud> context, String id, String part, List<Item> held, String source) {
        register(context, id, new CrosshairHud(ActionWheelContent.refineryParts(), List.of(), Map.of(PART, part), List.of(), held, 0,
            ActionWheelContent.call(source)));
    }

    private static void tag(Registerable<CrosshairHud> context, String id, TagKey<Block> tag) {
        register(context, id, new CrosshairHud(List.of(), List.of(tag), Map.of(), List.of(), List.of(), 0,
            ActionWheelContent.call("stored_goods")));
    }

    private static void register(Registerable<CrosshairHud> context, String id, CrosshairHud hud) {
        context.register(RegistryKey.of(DynamicRegistriesME.CROSSHAIR_HUD, MiddleEarth.id(id)), hud);
    }
}
