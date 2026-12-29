package net.sevenstars.middleearth.features.meals;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.network.RegistryByteBuf;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.network.codec.PacketCodecs;
import net.sevenstars.middleearth.features.meals.LaidMeals.Eater;

import java.util.List;

/**
 * Stamped on every dish of a laid meal and kept up to date as it is served, so a dish carries the meal's progress
 * with it: taking a dish away and setting it back lays the meal again with no more servings than it had left.
 */
public record MealShare(int servingsLeft, List<Eater> eaters) {
    public static final Codec<MealShare> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Codec.intRange(0, Meal.MAX_SERVINGS).fieldOf("servings_left").forGetter(MealShare::servingsLeft),
        Codec.list(Eater.CODEC, 0, Meal.MAX_SERVINGS).optionalFieldOf("eaters", List.of()).forGetter(MealShare::eaters)
    ).apply(instance, MealShare::new));
    public static final PacketCodec<RegistryByteBuf, MealShare> PACKET_CODEC = PacketCodecs.registryCodec(CODEC);

    /** A dish that has given up servings and holds less food than a fresh one; no recipe or station takes it. */
    public static boolean partEaten(ItemStack stack) {
        return stack.contains(Meals.MEAL_SHARE) && stack.contains(DataComponentTypes.FOOD);
    }
}
