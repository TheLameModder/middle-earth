package net.sevenstars.middleearth.datageneration.providers.dynamic;

import net.minecraft.item.Item;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;

/** Datagen: item lookups a dynamic registry's bootstrap needs, such as an ingredient that names an item tag. */
public final class BootstrapItems {
    private BootstrapItems() {
    }

    /** Any item in the tag; the entry is written as the tag's name, so the tag's contents stay its own. */
    public static Ingredient tag(Registerable<?> context, TagKey<Item> tag) {
        return Ingredient.ofTag(context.getRegistryLookup(RegistryKeys.ITEM).getOrThrow(tag));
    }
}
