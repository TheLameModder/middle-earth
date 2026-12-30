package net.sevenstars.middleearth.features.world.player;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtOps;

import java.util.function.Consumer;

/**
 * Writes one player data section only when it encodes in full. A failed or partial encode leaves the last saved copy
 * in place and hands the error to the caller to log.
 */
final class SectionEncoding {
    private SectionEncoding() {}

    static <T> boolean encodeInto(NbtCompound sections, String key, Codec<T> codec, T value, Consumer<String> onError) {
        DataResult<NbtElement> result = codec.encodeStart(NbtOps.INSTANCE, value);
        if (result.isSuccess()) {
            sections.put(key, result.getOrThrow());
            return true;
        }
        result.error().ifPresent(error -> onError.accept(error.message()));
        return false;
    }
}
