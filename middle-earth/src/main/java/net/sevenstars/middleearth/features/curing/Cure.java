package net.sevenstars.middleearth.features.curing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.world.World;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * What the drying rack cures one salted raw meat or fish into (data/<namespace>/middle-earth/curing): the result in open
 * air, and the one smoke gives where that differs. {@code look} names the hung models in items/hung_herb_display.json:
 * stages 0-2 while curing, 3 cured, 4 smoke-cured.
 */
public record Cure(Item input, String look, ItemStack air, Optional<ItemStack> smoke) {
    public static final String DRIED_STAGE = "3", SMOKED_STAGE = "4";

    public static final Codec<Cure> CODEC = RecordCodecBuilder.create(instance -> instance.group(
        Registries.ITEM.getCodec().fieldOf("input").forGetter(Cure::input),
        Codec.STRING.fieldOf("look").forGetter(Cure::look),
        ItemStack.CODEC.fieldOf("air").forGetter(Cure::air),
        ItemStack.CODEC.optionalFieldOf("smoke").forGetter(Cure::smoke)
    ).apply(instance, Cure::new));

    public ItemStack smoked() {
        return smoke.orElse(air);
    }

    public static @Nullable Cure of(World world, Item item) {
        Registry<Cure> cures = world.getRegistryManager().getOptional(Curing.CURE).orElse(null);
        if (cures == null) return null;
        for (Cure cure : cures) if (cure.input() == item) return cure;
        return null;
    }

    /** The hung look of anything the rack cures or has cured, with its fixed stage once cured; null if it never hangs there. */
    public static @Nullable String[] look(World world, Item item) {
        Registry<Cure> cures = world.getRegistryManager().getOptional(Curing.CURE).orElse(null);
        if (cures == null) return null;
        for (Cure cure : cures) {
            if (cure.input() == item) return new String[]{cure.look(), null};
            if (cure.air().isOf(item)) return new String[]{cure.look(), DRIED_STAGE};
            if (cure.smoke().isPresent() && cure.smoke().get().isOf(item)) return new String[]{cure.look(), SMOKED_STAGE};
        }
        return null;
    }
}
