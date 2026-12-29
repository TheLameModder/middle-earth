package net.sevenstars.middleearth.features.meals;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.entry.RegistryEntry;

/**
 * Well Fed: the bonus of a proper meal. It slows hunger (through HungerDrain) and does nothing else, so it stacks
 * cleanly with drinks. Level II comes from a feast shared by a fellowship.
 */
public final class WellFed extends StatusEffect {
    public static final int LEVEL_ONE = 0;
    public static final int LEVEL_TWO = 1;
    /** Share of exhaustion kept at level I and level II. */
    public static final float KEPT_LEVEL_ONE = 0.70F;
    public static final float KEPT_LEVEL_TWO = 0.55F;
    private static final int COLOR = 0xD9A54A;
    private static final int TICKS_PER_SECOND = 20;

    WellFed() {
        super(StatusEffectCategory.BENEFICIAL, COLOR);
    }

    /** Gives Well Fed unless the eater already has as much: a higher level, or the same level for longer. */
    static void grant(LivingEntity eater, RegistryEntry<StatusEffect> effect, int seconds, int level) {
        int ticks = seconds * TICKS_PER_SECOND;
        StatusEffectInstance current = eater.getStatusEffect(effect);
        if (current != null && (current.getAmplifier() > level || current.getAmplifier() == level && current.getDuration() >= ticks)) return;
        int keep = current == null ? 0 : current.getDuration();
        eater.addStatusEffect(new StatusEffectInstance(effect, Math.max(ticks, keep), level));
    }

    /** Raises an eater already Well Fed to level II for the time they have left. */
    static void raise(LivingEntity eater, RegistryEntry<StatusEffect> effect) {
        StatusEffectInstance current = eater.getStatusEffect(effect);
        if (current == null || current.getAmplifier() >= LEVEL_TWO) return;
        eater.addStatusEffect(new StatusEffectInstance(effect, current.getDuration(), LEVEL_TWO));
    }
}
