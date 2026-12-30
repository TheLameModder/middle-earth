package net.sevenstars.middleearth.features.cooking.brew.datagen;

import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.Registerable;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;

import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.cooking.brew.Brew;
import net.sevenstars.middleearth.registries.DynamicRegistriesME;

import java.util.ArrayList;
import java.util.List;

/**
 * Datagen: one brew, built up from a plain brew and then registered. Each setter names one way it differs; what is
 * left alone keeps the brew file's own default, so the written file holds only those differences.
 */
public final class BrewSpec {
    // a plain brew, as the brew file reads one with the field left out
    private static final int PLAIN_STRENGTH = 1;
    private static final int PLAIN_FERMENT_TICKS = 12000;
    private static final int PLAIN_NUTRITION = 2;
    private static final float PLAIN_SATURATION = 0.4F;
    private static final int WHITE_FOAM = 0xFFFFFF;
    private static final int NO_RIND = -1;

    private final Registerable<Brew> context;
    private final String name;
    private final int color;
    private int strength = PLAIN_STRENGTH;
    private int ferment = PLAIN_FERMENT_TICKS;
    private int nutrition = PLAIN_NUTRITION;
    private float saturation = PLAIN_SATURATION;
    private final List<StatusEffectInstance> effects = new ArrayList<>();
    private boolean frothy;
    private int foam = WHITE_FOAM;
    private boolean hot;
    private final List<RegistryEntry<StatusEffect>> clears = new ArrayList<>();
    private boolean cheese;
    private int rind = NO_RIND;
    private float aging;
    private float harm;
    private boolean ages = true;

    private BrewSpec(Registerable<Brew> context, String name, int color) {
        this.context = context;
        this.name = name;
        this.color = color;
    }

    /** A brew of this colour, registered under the mod's namespace by {@link #register}. */
    public static BrewSpec brew(Registerable<Brew> context, String name, int color) {
        return new BrewSpec(context, name, color);
    }

    /** How strong a drink it is, 0 (none) to 4. */
    public BrewSpec strength(int strength) {
        this.strength = strength;
        return this;
    }

    /** Ticks in the keg before it is ready. */
    public BrewSpec ferment(int ticks) {
        this.ferment = ticks;
        return this;
    }

    public BrewSpec food(int nutrition, float saturation) {
        this.nutrition = nutrition;
        this.saturation = saturation;
        return this;
    }

    public BrewSpec effect(RegistryEntry<StatusEffect> effect, int ticks) {
        return effect(effect, ticks, 0);
    }

    public BrewSpec effect(RegistryEntry<StatusEffect> effect, int ticks, int amplifier) {
        effects.add(new StatusEffectInstance(effect, ticks, amplifier));
        return this;
    }

    /** Pours with a head of foam, white unless {@link #foam} colours it. */
    public BrewSpec frothy() {
        this.frothy = true;
        return this;
    }

    public BrewSpec foam(int color) {
        this.foam = color;
        return this;
    }

    /** Served hot straight from the pot, never kegged. */
    public BrewSpec hot() {
        this.hot = true;
        return this;
    }

    /** Effects that drinking it takes away. */
    @SafeVarargs
    public final BrewSpec clears(RegistryEntry<StatusEffect>... effects) {
        clears.addAll(List.of(effects));
        return this;
    }

    /** A cheese, with this rind colour; the brew's own colour is the paste. */
    public BrewSpec cheese(int rind) {
        this.cheese = true;
        this.rind = rind;
        return this;
    }

    /** How many times longer its effects last once fully aged. */
    public BrewSpec aging(float times) {
        this.aging = times;
        return this;
    }

    /** Health taken on drinking. */
    public BrewSpec harm(float health) {
        this.harm = health;
        return this;
    }

    /** Drunk young (the clear spirits): it has no grades. */
    public BrewSpec drunkYoung() {
        this.ages = false;
        return this;
    }

    public void register() {
        context.register(RegistryKey.of(DynamicRegistriesME.BREW, MiddleEarth.id(name)), new Brew(color, strength,
            ferment, nutrition, saturation, List.copyOf(effects), frothy, foam, hot, List.copyOf(clears), cheese, rind,
            aging, harm, ages));
    }
}
