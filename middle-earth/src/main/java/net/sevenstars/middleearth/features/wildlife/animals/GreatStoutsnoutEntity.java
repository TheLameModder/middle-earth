package net.sevenstars.middleearth.features.wildlife.animals;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.attribute.DefaultAttributeContainer;
import net.minecraft.world.World;
import net.sevenstars.middleearth.entity.beasts.AbstractBeastEntity;

/**
 * The Great Stoutsnout: a rare, heavier Stoutsnout, slower but harder to stop and keener of nose. It is tamed,
 * ridden and bred as any Stoutsnout.
 */
public class GreatStoutsnoutEntity extends StoutsnoutEntity {
    private static final Stats STATS = new Stats(44, 52, 0.17, 0.21, 0.45, 0.50);
    private static final double KNOCKBACK_RESISTANCE = 0.7, ATTACK_DAMAGE = 6.0;
    private static final float FIND_BONUS = 1.5F, SECOND_TRUFFLE_CHANCE = 0.2F;

    public GreatStoutsnoutEntity(EntityType<? extends AbstractBeastEntity> type, World world) {
        super(type, world);
    }

    public static DefaultAttributeContainer.Builder createGreatStoutsnoutAttributes() {
        return attributes(STATS, KNOCKBACK_RESISTANCE, ATTACK_DAMAGE);
    }

    @Override
    public Stats stats() {
        return STATS;
    }

    @Override
    public float truffleFindBonus() {
        return FIND_BONUS;
    }

    @Override
    public float secondTruffleChance() {
        return SECOND_TRUFFLE_CHANCE;
    }
}
