package net.sevenstars.middleearth.features.cooking.herb;

import net.minecraft.component.ComponentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ConsumableComponent;
import net.minecraft.component.type.FoodComponent;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.consume.ConsumeEffect;
import net.minecraft.item.consume.RemoveEffectsConsumeEffect;
import net.minecraft.network.codec.PacketCodecs;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.item.DataComponentTypesME;

import java.util.ArrayList;
import java.util.List;

/**
 * One seasoning on a crockpot dish or a spit roast: a herb gives +1 nutrition and saturation fresh, +2 dried, and
 * eating it clears the herb's bad effect; a truffle or truffle oil gives +3 and clears nothing. The seasoning is kept
 * on the food for its tooltip, and a seasoned food takes no second seasoning.
 */
public final class Seasoning {
    public static final ComponentType<Item> SEASONED = Registry.register(Registries.DATA_COMPONENT_TYPE, MiddleEarth.id("seasoned"),
            ComponentType.<Item>builder().codec(Registries.ITEM.getCodec()).packetCodec(PacketCodecs.registryValue(RegistryKeys.ITEM)).build());

    private Seasoning() {
    }

    public static final int FRESH_BONUS = 1, DRIED_BONUS = 2, TRUFFLE_BONUS = 3;

    public static boolean isSeasoning(ItemStack stack) {
        return stack.isIn(HerbItems.SEASONINGS);
    }

    /** What {@code seasoning} adds to a dish's nutrition and saturation; 0 when it seasons nothing. */
    public static int bonus(Item seasoning) {
        if (seasoning == HerbItems.TRUFFLE || seasoning == HerbItems.TRUFFLE_OIL) return TRUFFLE_BONUS;
        if (Herb.of(seasoning) == null) return 0;
        return HerbItems.isDried(seasoning) ? DRIED_BONUS : FRESH_BONUS;
    }

    /** True when {@code food} could take {@code seasoning}: a food, not a drink, not yet seasoned. */
    public static boolean takes(ItemStack food, Item seasoning) {
        return bonus(seasoning) > 0 && food.contains(DataComponentTypes.FOOD) && !food.contains(SEASONED)
                && !food.contains(DataComponentTypesME.BREW);
    }

    /** Seasons {@code food} in place with {@code seasoning} when it takes it; returns it either way. */
    public static ItemStack season(ItemStack food, Item seasoning) {
        if (!takes(food, seasoning)) return food;
        Herb kind = Herb.of(seasoning);
        int bonus = bonus(seasoning);
        FoodComponent was = food.get(DataComponentTypes.FOOD);
        food.set(DataComponentTypes.FOOD, new FoodComponent(was.nutrition() + bonus, was.saturation() + bonus, was.canAlwaysEat()));
        ConsumableComponent use = food.get(DataComponentTypes.CONSUMABLE);
        if (use != null) {
            List<ConsumeEffect> effects = new ArrayList<>(use.onConsumeEffects());
            if (kind != null && kind.cure() != null) effects.add(new RemoveEffectsConsumeEffect(kind.cure()));
            food.set(DataComponentTypes.CONSUMABLE, new ConsumableComponent(use.consumeSeconds(), use.useAction(), use.sound(),
                    use.hasConsumeParticles(), effects));
        }
        food.set(SEASONED, seasoning);
        return food;
    }
}
