package net.sevenstars.middleearth.features.instruments.datagen;

import net.minecraft.item.Item;
import net.minecraft.item.ItemConvertible;
import net.minecraft.data.recipe.RecipeGenerator;
import net.minecraft.item.Items;
import net.minecraft.recipe.book.RecipeCategory;

import net.sevenstars.middleearth.datageneration.providers.recipes.RecipeKit;
import net.sevenstars.middleearth.features.artisan.datagen.ArtisanTableRecipeJsonBuilder;
import net.sevenstars.middleearth.features.instruments.Instruments;
import net.sevenstars.middleearth.resources.datas.common.DispositionType;

/**
 * Datagen: the instruments' artisan-table recipes. Each instrument is put together from its three carved pieces and
 * one binding material, under the table's instrument tab, open to any disposition.
 */
public final class InstrumentRecipeContent {
    private static final String TAB = "instrument";

    private InstrumentRecipeContent() {
    }

    public static void generate(RecipeKit kit) {
        instrument(kit, Instruments.DWARVEN_DRUM_ITEM, Instruments.DWARVEN_DRUM_SHELL, Instruments.DWARVEN_DRUM_RIM,
            Instruments.DWARVEN_DRUM_BEATER, Items.LEATHER);
        instrument(kit, Instruments.ELVEN_FLUTE_ITEM, Instruments.ELVEN_FLUTE_HEAD_JOINT, Instruments.ELVEN_FLUTE_BODY,
            Instruments.ELVEN_FLUTE_FOOT_JOINT, Items.HONEYCOMB);
        instrument(kit, Instruments.ELVEN_HARP_ITEM, Instruments.ELVEN_HARP_PILLAR, Instruments.ELVEN_HARP_NECK,
            Instruments.ELVEN_HARP_SOUNDBOX, Items.STRING);
        instrument(kit, Instruments.SIGNAL_HORN_ITEM, Instruments.SIGNAL_HORN_MOUTHPIECE, Instruments.SIGNAL_HORN_BODY,
            Instruments.SIGNAL_HORN_BELL, Items.LEATHER);
    }

    // "<instrument>_artisan", unlocked by holding its first piece
    private static void instrument(RecipeKit kit, Item instrument, ItemConvertible first, ItemConvertible second,
                                   ItemConvertible third, ItemConvertible binding) {
        ArtisanTableRecipeJsonBuilder builder = ArtisanTableRecipeJsonBuilder.createArtisanRecipe(kit.items(),
                RecipeCategory.MISC, instrument.getDefaultStack(), TAB, DispositionType.NEUTRAL)
            .input(first).input(second).input(third).input(binding);
        kit.offer(RecipeGenerator.getItemPath(instrument) + "_artisan", builder, first);
    }
}
