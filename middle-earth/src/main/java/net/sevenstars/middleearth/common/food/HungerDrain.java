package net.sevenstars.middleearth.common.food;

import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.registry.entry.RegistryEntry;

import java.util.ArrayList;
import java.util.List;

/**
 * Status effects that slow hunger. Each registers the share of exhaustion it lets through at each level; several at
 * once multiply. Registration happens once at mod init; the list is read-only afterwards.
 */
public final class HungerDrain {
    private static final List<Entry> ENTRIES = new ArrayList<>();

    private HungerDrain() {
    }

    /** {@code kept[level]} is the share kept at that amplifier; higher levels use the last value. */
    public static void add(RegistryEntry<StatusEffect> effect, float... kept) {
        for (Entry entry : ENTRIES) {
            if (entry.effect.equals(effect)) throw new IllegalStateException("Hunger drain already set for " + effect.getIdAsString());
        }
        if (kept.length == 0) throw new IllegalArgumentException("No drain levels for " + effect.getIdAsString());
        ENTRIES.add(new Entry(effect, kept.clone()));
    }

    /** The exhaustion left once every hunger-slowing effect on the player has had its share. */
    public static float scale(PlayerEntity player, float exhaustion) {
        float scaled = exhaustion;
        for (int i = 0; i < ENTRIES.size(); i++) {
            Entry entry = ENTRIES.get(i);
            StatusEffectInstance active = player.getStatusEffect(entry.effect);
            if (active != null) scaled *= entry.kept[Math.min(active.getAmplifier(), entry.kept.length - 1)];
        }
        return scaled;
    }

    private record Entry(RegistryEntry<StatusEffect> effect, float[] kept) {
    }
}
