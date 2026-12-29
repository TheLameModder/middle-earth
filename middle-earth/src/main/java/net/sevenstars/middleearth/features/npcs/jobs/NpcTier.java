package net.sevenstars.middleearth.features.npcs.jobs;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringIdentifiable;
import net.minecraft.util.math.random.Random;

import java.util.List;

/**
 * How far a resident has come in its profession. Novices only help; apprentices begin the core work; journeymen do the
 * whole of it; masters add their settlement buff and their people's rare crafts.
 */
public enum NpcTier implements StringIdentifiable {
    NOVICE("novice"),
    APPRENTICE("apprentice"),
    JOURNEYMAN("journeyman"),
    MASTER("master");

    public static final Codec<NpcTier> CODEC = StringIdentifiable.createCodec(NpcTier::values);
    private static final NpcTier[] VALUES = values();
    private final String name;

    NpcTier(String name) {
        this.name = name;
    }

    public static NpcTier byIndex(int index) {
        return VALUES[Math.clamp(index, 0, VALUES.length - 1)];
    }

    public NpcTier atMost(NpcTier cap) {
        return ordinal() <= cap.ordinal() ? this : cap;
    }

    /** One tier from odds in Novice to Master order. Missing or zero odds give a Novice. */
    public static NpcTier roll(List<Integer> odds, Random random) {
        int total = 0;
        for (int i = 0; i < Math.min(odds.size(), VALUES.length); i++)
            total += Math.max(0, odds.get(i));
        if (total <= 0)
            return NOVICE;
        int pick = random.nextInt(total);
        for (int i = 0; i < Math.min(odds.size(), VALUES.length); i++) {
            pick -= Math.max(0, odds.get(i));
            if (pick < 0)
                return VALUES[i];
        }
        return NOVICE;
    }

    @Override
    public String asString() {
        return name;
    }
}
