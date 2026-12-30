package net.sevenstars.middleearth.features.wildlife.datagen;

import net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit;
import net.sevenstars.middleearth.features.wildlife.EastBrews;
import net.sevenstars.middleearth.features.wildlife.EastFish;
import net.sevenstars.middleearth.features.wildlife.animals.EastAnimals;
import net.sevenstars.middleearth.features.wildlife.animals.ShirePonies;
import net.sevenstars.middleearth.features.wildlife.animals.Stoutsnouts;
import net.sevenstars.middleearth.features.wildlife.saddlebags.Saddlebags;

import static net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit.item;

/**
 * Datagen: the item icons of the eastern fish and brews, the wild animals' eggs and drops, and the saddlebags.
 */
public final class WildlifeItemModels {
    private WildlifeItemModels() {
    }

    public static void generate(ItemModelKit kit) {
        eastAnimals(kit);
        eastFish(kit);
        eastBrews(kit);
        saddlebags(kit);
        shirePonies(kit);
        stoutsnouts(kit);
    }

    // The east animals items, each a flat icon.
    private static void eastAnimals(ItemModelKit kit) {
        kit.flat(EastAnimals.BROWN_BEAR_SPAWN_EGG);
        kit.flat(EastAnimals.RAVEN_SPAWN_EGG);
        kit.flat(EastAnimals.THRUSH_SPAWN_EGG);
    }

    // The east fish items, each a flat icon.
    private static void eastFish(ItemModelKit kit) {
        kit.flat(EastFish.COOKED_CARP);
        kit.flat(EastFish.COOKED_PERCH);
        kit.flat(EastFish.COOKED_PIKE);
        kit.flat(EastFish.COOKED_STURGEON);
    }

    // The east brews items, each a flat icon.
    private static void eastBrews(ItemModelKit kit) {
        kit.flat(EastBrews.PICKLED_SAMPHIRE);
        kit.flat(EastBrews.SEA_BUCKTHORN_JAM);
    }

    // The saddlebags items, each a flat icon.
    private static void saddlebags(ItemModelKit kit) {
        kit.flat(Saddlebags.SADDLEBAGS);
    }

    // The shire ponies items, each a flat icon.
    private static void shirePonies(ItemModelKit kit) {
        kit.flat(ShirePonies.SHIRE_PONY_SPAWN_EGG);
    }

    // The stoutsnouts items, each a flat icon.
    private static void stoutsnouts(ItemModelKit kit) {
        kit.flat(Stoutsnouts.STOUTSNOUT_BOAR_SPAWN_EGG);
        kit.flat(Stoutsnouts.GREAT_STOUTSNOUT_SPAWN_EGG, item("stoutsnout_boar_spawn_egg"));
    }
}
