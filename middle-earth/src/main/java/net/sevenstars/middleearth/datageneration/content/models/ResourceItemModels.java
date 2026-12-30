package net.sevenstars.middleearth.datageneration.content.models;

import net.minecraft.util.Identifier;

import net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit;
import net.sevenstars.middleearth.item.ResourceItemsME;

import static net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit.item;

/**
 * Datagen: item icons for the relic finds and the gem notes; every grade of notes shares one icon.
 */
public final class ResourceItemModels {
    private static final Identifier GEM_NOTES = item("gem_notes");

    private ResourceItemModels() {
    }

    public static void generate(ItemModelKit kit) {
        resource(kit);
        models(kit);
        notes(kit);
    }

    // The resource items, each a flat icon.
    private static void resource(ItemModelKit kit) {
        kit.flat(ResourceItemsME.EREGION_SEAL);
        kit.flat(ResourceItemsME.FEANORIAN_STAR_BROOCH);
        kit.flat(ResourceItemsME.GOLDEN_FLOWER_CLASP);
        kit.flat(ResourceItemsME.NOLDORIN_MOSAIC_TILE);
        kit.flat(ResourceItemsME.NOLDORIN_POTTERY_SHARD);
        kit.flat(ResourceItemsME.SERPENT_TOKEN);
    }

    // Models with no item of their own, used by hand-made definitions or renderers.
    private static void models(ItemModelKit kit) {
        kit.model("gem_notes");
    }

    // Every grade of gem notes, drawn with the one notes icon.
    private static void notes(ItemModelKit kit) {
        ResourceItemsME.GEM_NOTES.values().forEach(notes -> kit.asModel(notes, GEM_NOTES));
    }
}
