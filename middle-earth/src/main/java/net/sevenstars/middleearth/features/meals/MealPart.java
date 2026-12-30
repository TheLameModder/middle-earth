package net.sevenstars.middleearth.features.meals;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.Ingredient;
import net.minecraft.text.Text;
import net.minecraft.text.TranslatableTextContent;

import java.util.Optional;

/**
 * One place at a meal: an item or tag, and optionally the name the dish must carry (a named stew from the crockpot,
 * which is a plain stew item with its own name).
 */
public record MealPart(Ingredient item, Optional<String> named) {
    public static final Codec<MealPart> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Ingredient.CODEC.fieldOf("item").forGetter(MealPart::item),
        Codec.STRING.optionalFieldOf("named").forGetter(MealPart::named)
    ).apply(instance, MealPart::new));

    // matched on the item alone: Ingredient.test refuses a part-eaten dish, which must still lay its meal again
    public boolean test(ItemStack stack) {
        if (stack.isEmpty() || !item.acceptsItem(stack.getRegistryEntry())) return false;
        return named.isEmpty() || named.get().equals(nameKey(stack));
    }

    private static String nameKey(ItemStack stack) {
        Text name = stack.get(DataComponentTypes.ITEM_NAME);
        return name != null && name.getContent() instanceof TranslatableTextContent translatable ? translatable.getKey() : "";
    }
}
