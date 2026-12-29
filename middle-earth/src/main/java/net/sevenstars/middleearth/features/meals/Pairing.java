package net.sevenstars.middleearth.features.meals;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.recipe.Ingredient;
import net.minecraft.util.Identifier;

import java.util.List;

/** A dish that goes with a drink: eating {@code dish} soon after one of {@code drinks} gives a short Well Fed. */
public record Pairing(Ingredient dish, List<Identifier> drinks, int seconds) {
    private static final int DEFAULT_SECONDS = 120;
    private static final int MAX_DRINKS = 32;

    public static final Codec<Pairing> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Ingredient.CODEC.fieldOf("dish").forGetter(Pairing::dish),
        Codec.list(Identifier.CODEC, 1, MAX_DRINKS).fieldOf("drinks").forGetter(Pairing::drinks),
        Codec.intRange(1, Meal.MAX_WELL_FED_SECONDS).optionalFieldOf("seconds", DEFAULT_SECONDS).forGetter(Pairing::seconds)
    ).apply(instance, Pairing::new));
}
