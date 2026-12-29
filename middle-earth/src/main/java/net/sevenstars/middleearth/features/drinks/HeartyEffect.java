package net.sevenstars.middleearth.features.drinks;

import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.registry.tag.DamageTypeTags;

/**
 * Well fed and in good heart: damage taken is cut by 5% a level, after armour and beside Resistance, which only the
 * great rings give. Like every effect, a new dose only replaces a stronger or longer one, so levels never stack.
 */
public class HeartyEffect extends StatusEffect {
    static final float CUT_PER_LEVEL = 0.05F;

    HeartyEffect() {
        super(StatusEffectCategory.BENEFICIAL, 0xB5562E);
    }

    /** The damage left once Hearty has taken its share; damage that passes through Resistance passes through this too. */
    public static float reduce(LivingEntity entity, DamageSource source, float amount) {
        if (amount <= 0 || source.isIn(DamageTypeTags.BYPASSES_EFFECTS) || source.isIn(DamageTypeTags.BYPASSES_RESISTANCE)) return amount;
        StatusEffectInstance hearty = entity.getStatusEffect(Drinks.HEARTY);
        if (hearty == null) return amount;
        return amount * Math.max(0F, 1F - CUT_PER_LEVEL * (hearty.getAmplifier() + 1));
    }
}
