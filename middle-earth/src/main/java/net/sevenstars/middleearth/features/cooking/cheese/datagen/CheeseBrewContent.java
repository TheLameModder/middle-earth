package net.sevenstars.middleearth.features.cooking.cheese.datagen;

import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.registry.Registerable;

import net.sevenstars.middleearth.features.cooking.brew.Brew;
import net.sevenstars.middleearth.features.drinks.Drinks;

import static net.sevenstars.middleearth.features.cooking.brew.datagen.BrewSpec.brew;

/**
 * Datagen: the cheeses, kept as brews so a curd ripens as a keg ages. The colour is the paste, the rind its own;
 * a full pot of milk sets the curd (see the crockpot recipes).
 */
public final class CheeseBrewContent {
    private CheeseBrewContent() {
    }

    public static void bootstrap(Registerable<Brew> context) {
        cheeses(context);
    }

    // Each cheese, by the curd it ripens from.
    private static void cheeses(Registerable<Brew> context) {
        brew(context, "dwarven_cheese", 0xE8C27A).strength(0).ferment(96000).food(3, 3.6F).effect(Drinks.HEARTY, 1200)
            .cheese(0x6B4424).register();
        brew(context, "elven_cheese", 0xFBF3D2).strength(0).ferment(24000).food(3, 3.6F)
            .effect(StatusEffects.REGENERATION, 200).cheese(0xE8D79A).register();
        brew(context, "farmhouse_cheese", 0xF2E6C2).strength(0).ferment(24000).food(3, 3.6F).cheese(0xD9C58E)
            .register();
        brew(context, "gondor_cheese", 0xF4EEDC).strength(0).ferment(48000).food(3, 3.6F).cheese(0x9AA36A).register();
        brew(context, "hard_cheese", 0xF2C94C).strength(0).ferment(72000).food(3, 3.6F).cheese(0xC7953A).register();
        brew(context, "shire_cheese", 0xF7F2E2).strength(0).ferment(24000).food(3, 3.6F).cheese(0xE6DCC0).register();
    }
}
