package net.sevenstars.middleearth.features.cooking.datagen;

import net.minecraft.item.Item;
import net.minecraft.item.ItemConvertible;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.Ingredient;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;

import net.sevenstars.middleearth.datageneration.providers.recipes.RecipeKit;
import net.sevenstars.middleearth.features.cooking.recipe.CrockpotRecipe;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Datagen: one crockpot recipe, built up and then exported as its recipe record. The ingredient count the record
 * keeps is taken from the ingredients themselves, so the two always agree.
 */
public final class PotRecipe {
    private final RecipeKit kit;
    private final String id;
    private final ItemStack output;
    private final List<Ingredient> inputs = new ArrayList<>();
    private Optional<Identifier> liquid = Optional.empty();
    private boolean fullPot;

    PotRecipe(RecipeKit kit, String id, ItemStack output) {
        this.kit = kit;
        this.id = id;
        this.output = output;
    }

    public PotRecipe input(ItemConvertible... items) {
        for (ItemConvertible item : items) inputs.add(Ingredient.ofItem(item));
        return this;
    }

    public PotRecipe input(TagKey<Item> tag) {
        inputs.add(kit.tag(tag));
        return this;
    }

    /** One slot that takes any of the given items. */
    public PotRecipe input(Ingredient anyOf) {
        inputs.add(anyOf);
        return this;
    }

    /** The liquid it cooks in: milk or a finished brew, in place of water. */
    public PotRecipe liquid(Identifier liquid) {
        this.liquid = Optional.of(liquid);
        return this;
    }

    /** Needs the pot full of its liquid. */
    public PotRecipe fullPot() {
        this.fullPot = true;
        return this;
    }

    public void offer() {
        kit.special(id, new CrockpotRecipe(inputs.size(), List.copyOf(inputs), output, liquid, fullPot));
    }
}
