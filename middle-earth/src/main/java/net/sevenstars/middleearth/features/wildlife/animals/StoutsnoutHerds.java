package net.sevenstars.middleearth.features.wildlife.animals;

import net.minecraft.util.math.random.Random;

/** How often a Great Stoutsnout turns up: with a wild herd, or as the young of a pair. */
public final class StoutsnoutHerds {
    /** The share of wild herds that have a Great Stoutsnout among them. */
    public static final float WILD_GREAT_CHANCE = 0.08F;
    /** The chance a young one is Great, by how many of its parents are. */
    private static final float[] BRED_GREAT_CHANCE = {0.03F, 0.25F, 0.60F};

    private StoutsnoutHerds() {
    }

    public static float bredGreatChance(int greatParents) {
        return BRED_GREAT_CHANCE[Math.clamp(greatParents, 0, BRED_GREAT_CHANCE.length - 1)];
    }

    public static boolean bredGreat(int greatParents, Random random) {
        return random.nextFloat() < bredGreatChance(greatParents);
    }

    public static boolean wildGreat(Random random) {
        return random.nextFloat() < WILD_GREAT_CHANCE;
    }
}
