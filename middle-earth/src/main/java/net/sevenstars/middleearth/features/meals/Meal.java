package net.sevenstars.middleearth.features.meals;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * A named meal laid on a table: {@code dishes} on plates or in set bowls, and one of {@code drinks} (brew ids) set
 * down in a vessel nearby. Named drinks count as the brew they are made from. A feast serves a fellowship.
 */
public record Meal(String name, List<MealPart> dishes, List<Identifier> drinks, int servings, boolean feast, int wellFedSeconds) {
    public static final int MIN_DISHES = 3;
    public static final int MAX_DISHES = 5;
    private static final int MAX_DRINKS = 32;
    private static final int DEFAULT_SERVINGS = 4;
    private static final int DEFAULT_WELL_FED_SECONDS = 600;
    public static final int MAX_SERVINGS = 16;
    /** Longest Well Fed a meal may give (400 minutes), which keeps the tick maths far from overflow. */
    public static final int MAX_WELL_FED_SECONDS = 24000;

    public static final Codec<Meal> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.STRING.fieldOf("name").forGetter(Meal::name),
        Codec.list(MealPart.CODEC, MIN_DISHES, MAX_DISHES).fieldOf("dishes").forGetter(Meal::dishes),
        Codec.list(Identifier.CODEC, 1, MAX_DRINKS).fieldOf("drinks").forGetter(Meal::drinks),
        Codec.intRange(1, MAX_SERVINGS).optionalFieldOf("servings", DEFAULT_SERVINGS).forGetter(Meal::servings),
        Codec.BOOL.optionalFieldOf("feast", false).forGetter(Meal::feast),
        Codec.intRange(1, MAX_WELL_FED_SECONDS).optionalFieldOf("well_fed_seconds", DEFAULT_WELL_FED_SECONDS).forGetter(Meal::wellFedSeconds)
    ).apply(instance, Meal::new));

    public boolean takes(Identifier brew) {
        return drinks.contains(brew);
    }
}
