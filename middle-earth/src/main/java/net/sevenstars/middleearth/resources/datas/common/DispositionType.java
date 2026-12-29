package net.sevenstars.middleearth.resources.datas.common;

import net.minecraft.text.MutableText;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import org.jetbrains.annotations.Nullable;

public enum DispositionType {
    GOOD,
    NEUTRAL,
    EVIL;

    /** The disposition a stored name stands for, in any case; null for an empty or unknown name. */
    public static @Nullable DispositionType parse(@Nullable String name) {
        if (name == null || name.isBlank()) return null;
        for (DispositionType type : values()) {
            if (type.name().equalsIgnoreCase(name.strip())) return type;
        }
        return null;
    }

    @Override
    public String toString() {
        return super.toString().toLowerCase(java.util.Locale.ROOT);
    }

    public MutableText getName() {
        return Text.translatable("disposition.".concat(Identifier.of(MiddleEarth.MOD_ID, toString()).toTranslationKey()));
    }
}
