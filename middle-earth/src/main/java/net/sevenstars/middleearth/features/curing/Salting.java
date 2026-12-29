package net.sevenstars.middleearth.features.curing;

import net.minecraft.component.ComponentType;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.item.ItemStack;
import net.minecraft.network.codec.PacketCodec;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.text.Text;
import net.minecraft.util.Unit;
import net.sevenstars.middleearth.MiddleEarth;

/** Raw meat or fish rubbed with salt, ready for the drying rack; the stack is named "Salted ..." so it reads at a glance. */
public final class Salting {
    public static final String NAME = "item." + MiddleEarth.MOD_ID + ".salted";
    public static final ComponentType<Unit> SALTED = Registry.register(Registries.DATA_COMPONENT_TYPE, MiddleEarth.id("salted"),
            ComponentType.<Unit>builder().codec(Unit.CODEC).packetCodec(PacketCodec.unit(Unit.INSTANCE)).build());

    private Salting() {
    }

    public static boolean isSalted(ItemStack stack) {
        return stack.contains(SALTED);
    }

    /** A salted copy of {@code raw}, {@code count} strong. */
    public static ItemStack salted(ItemStack raw, int count) {
        ItemStack salted = raw.copyWithCount(count);
        salted.set(SALTED, Unit.INSTANCE);
        salted.set(DataComponentTypes.ITEM_NAME, Text.translatable(NAME, raw.getItemName()));
        return salted;
    }
}
