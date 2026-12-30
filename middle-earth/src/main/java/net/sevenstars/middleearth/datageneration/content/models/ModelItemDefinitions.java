package net.sevenstars.middleearth.datageneration.content.models;

import net.minecraft.item.Item;
import net.minecraft.registry.Registries;

import net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit;
import net.sevenstars.middleearth.features.cooking.CookingItems;
import net.sevenstars.middleearth.features.silmarils.SilmarilItems;
import net.sevenstars.middleearth.item.ResourceItemsME;

import java.util.List;

import static net.sevenstars.middleearth.datageneration.providers.models.ItemModelKit.item;

/**
 * Datagen: the definitions of items whose item model is shaped by hand (or by {@link ChildItemModels}): each
 * names the item model of its own name.
 */
public final class ModelItemDefinitions {
    private ModelItemDefinitions() {
    }

    public static void generate(ItemModelKit kit) {
        for (Item item : List.of(
            // grooming kits
            ResourceItemsME.DWARVEN_GROOMING_KIT, ResourceItemsME.CRUDE_GROOMING_TOOLS,
            ResourceItemsME.ELVEN_GROOMING_SET, ResourceItemsME.HOBBIT_BARBERS_KIT, ResourceItemsME.MANNISH_BARBERS_SET,
            // the silmarils
            SilmarilItems.SILMARIL_OF_THE_EARTH, SilmarilItems.SILMARIL_OF_THE_SEA, SilmarilItems.SILMARIL_OF_THE_SKY,
            // the hearth grille
            CookingItems.HEARTH_GRILLE)) {
            kit.asModel(item, item(Registries.ITEM.getId(item).getPath()));
        }
    }
}
