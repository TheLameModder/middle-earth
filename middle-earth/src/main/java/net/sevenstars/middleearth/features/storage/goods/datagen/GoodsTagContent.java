package net.sevenstars.middleearth.features.storage.goods.datagen;

import net.minecraft.block.Block;
import net.minecraft.data.tag.ProvidedTagBuilder;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.cooking.barley.BarleyItems;
import net.sevenstars.middleearth.features.cooking.caraway.CarawayItems;
import net.sevenstars.middleearth.features.cooking.herb.Herb;
import net.sevenstars.middleearth.features.cooking.herb.HerbItems;
import net.sevenstars.middleearth.features.cooking.lembas.LembasBlocks;
import net.sevenstars.middleearth.features.cooking.lembas.LembasItems;
import net.sevenstars.middleearth.features.cooking.orchard.OrchardItems;
import net.sevenstars.middleearth.features.dishes.DishIngredients;
import net.sevenstars.middleearth.features.farming.FarmingItems;
import net.sevenstars.middleearth.features.farming.stake.StakedCrops;
import net.sevenstars.middleearth.features.storage.StorageBlocks;
import net.sevenstars.middleearth.features.storage.goods.GoodsTags;

import java.util.function.Function;

/**
 * The goods boxes' item and block tags, for the tag providers to write. A basket takes food, crops, seeds and flowers;
 * a crate takes all of that and the raw materials besides; the goods drawn as lying items are the foods and crops.
 * Tags this mod's item tag provider makes are added as checked references, so a missing one fails the run; every other
 * tag (the shared convention tags, vanilla's, and this mod's still-authored ones) is forced in, since the provider
 * can't see it.
 */
public final class GoodsTagContent {
    private GoodsTagContent() {
    }

    /** Fills the goods item tags through the item tag provider's builder. */
    public static void items(Function<TagKey<Item>, ProvidedTagBuilder<Item, Item>> tags) {
        basket(tags.apply(GoodsTags.BASKET_STORABLE));
        crate(tags.apply(GoodsTags.CRATE_STORABLE));
        tags.apply(GoodsTags.SHOWN_AS_ITEMS)
            .forceAddTag(c("foods")).forceAddTag(c("crops")).forceAddTag(c("eggs"))
            .addTag(own("orchard_fruit")).addTag(own("herbs")).forceAddTag(own("berries"))
            .addTag(own("nuts")).forceAddTag(own("vegetable"))
            .add(HerbItems.TRUFFLE);
    }

    /** Fills the goods block tag through the block tag provider's builder. */
    public static void blocks(Function<TagKey<Block>, ProvidedTagBuilder<Block, Block>> tags) {
        tags.apply(GoodsTags.GOODS_BOXES).add(StorageBlocks.GOODS_CRATE, StorageBlocks.GOODS_BASKET);
    }

    private static void basket(ProvidedTagBuilder<Item, Item> basket) {
        basket.forceAddTag(c("foods")).forceAddTag(c("crops")).forceAddTag(c("seeds")).forceAddTag(c("eggs"))
            .forceAddTag(c("mushrooms")).forceAddTag(vanilla("flowers")).forceAddTag(vanilla("saplings"))
            .addTag(own("herbs")).forceAddTag(own("berries")).addTag(own("nuts"))
            .addTag(own("orchard_fruit")).forceAddTag(own("vegetable")).forceAddTag(own("mushrooms"))
            .addTag(own("eggs")).addTag(own("seasonings"));
        basket.add(HerbItems.TRUFFLE, BarleyItems.BARLEY, DishIngredients.OATS, LembasItems.LEMBAS_GRAIN,
            LembasBlocks.WILD_LEMBAS_GRAIN.asItem(), OrchardItems.FLOUR, BarleyItems.MALT, BarleyItems.SMOKED_MALT);
        basket.add(BarleyItems.BARLEY_SEEDS, StakedCrops.BEAN_SEEDS, FarmingItems.BELL_PEPPER_SEEDS,
            CarawayItems.CARAWAY_SEEDS, herbSeeds(Herb.CHAMOMILE), herbSeeds(Herb.COMFREY), FarmingItems.CUCUMBER_SEEDS,
            herbSeeds(Herb.FEVERFEW), FarmingItems.FLAX_SEEDS, StakedCrops.HOP_SEEDS, LembasItems.LEMBAS_GRAIN_SEEDS,
            FarmingItems.LETTUCE_SEEDS, herbSeeds(Herb.MARJORAM), herbSeeds(Herb.MINT), herbSeeds(Herb.PARSLEY),
            FarmingItems.PIPEWEED_SEEDS, StakedCrops.RED_GRAPE_SEEDS, herbSeeds(Herb.SAGE), herbSeeds(Herb.THYME),
            FarmingItems.TOMATO_SEEDS, StakedCrops.WHITE_GRAPE_SEEDS, herbSeeds(Herb.YARROW));
    }

    private static void crate(ProvidedTagBuilder<Item, Item> crate) {
        crate.addTag(GoodsTags.BASKET_STORABLE)
            .forceAddTag(c("ingots")).forceAddTag(c("nuggets")).forceAddTag(c("raw_materials")).forceAddTag(c("gems"))
            .forceAddTag(c("dusts")).forceAddTag(c("ores")).forceAddTag(vanilla("coals")).forceAddTag(c("leathers"))
            .forceAddTag(c("strings")).forceAddTag(c("bones")).forceAddTag(c("feathers")).forceAddTag(c("slime_balls"))
            .forceAddTag(c("rods/wooden")).forceAddTag(vanilla("wool"))
            .add(Items.CLAY_BALL, Items.FLINT, Items.BONE_MEAL);
        for (String metal : new String[] {"copper", "iron", "gold", "tin", "lead", "silver"}) {
            crate.forceAddTag(own(metal));
        }
        crate.addTag(own("zinc"));
        for (String metal : new String[] {"mithril", "steel_ingots", "steel_nuggets", "quartz"}) {
            crate.forceAddTag(own(metal));
        }
        crate.addTag(own("salt")).addTag(own("bones")).addTag(own("feathers"));
    }

    private static Item herbSeeds(Herb herb) {
        return HerbItems.SEEDS.get(herb);
    }

    private static TagKey<Item> c(String path) {
        return TagKey.of(RegistryKeys.ITEM, Identifier.of("c", path));
    }

    private static TagKey<Item> vanilla(String path) {
        return TagKey.of(RegistryKeys.ITEM, Identifier.ofVanilla(path));
    }

    private static TagKey<Item> own(String path) {
        return TagKey.of(RegistryKeys.ITEM, MiddleEarth.id(path));
    }
}
