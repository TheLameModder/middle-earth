package net.sevenstars.middleearth.features.meals;

import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;

/**
 * Drink-and-dish pairings. The last brew a player drank is kept on them in memory only (it is gone after a relog);
 * eating a dish that pairs with it within the window gives a short Well Fed.
 */
public final class Pairings {
    /** How long after a drink a paired dish still counts. */
    static final long WINDOW_TICKS = 2 * 60 * 20;

    record LastDrink(Identifier brew, long tick) {
    }

    static final AttachmentType<LastDrink> LAST_DRINK = AttachmentRegistry.create(MiddleEarth.id("last_drink"));

    private Pairings() {
    }

    static void drank(LivingEntity drinker, Identifier brew) {
        if (drinker instanceof PlayerEntity && drinker.getEntityWorld() instanceof ServerWorld world) {
            drinker.setAttached(LAST_DRINK, new LastDrink(brew, world.getServer().getTicks()));
        }
    }

    /** Called when anything is eaten, from the hand or from a table. */
    public static void ate(LivingEntity eater, ItemStack food) {
        if (!(eater instanceof PlayerEntity) || !(eater.getEntityWorld() instanceof ServerWorld world)) return;
        LastDrink last = eater.getAttached(LAST_DRINK);
        if (last == null || world.getServer().getTicks() - last.tick() > WINDOW_TICKS) return;
        world.getRegistryManager().getOptional(Meals.PAIRING).ifPresent(pairings -> grantFirst(eater, food, last.brew(), pairings));
    }

    private static void grantFirst(LivingEntity eater, ItemStack food, Identifier brew, Registry<Pairing> pairings) {
        for (Pairing pairing : pairings) {
            if (pairing.drinks().contains(brew) && pairing.dish().test(food)) {
                WellFed.grant(eater, Meals.WELL_FED, pairing.seconds(), WellFed.LEVEL_ONE);
                return;
            }
        }
    }
}
