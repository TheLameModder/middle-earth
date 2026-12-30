package net.sevenstars.middleearth.features.world.player;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.DynamicOps;
import com.mojang.serialization.Encoder;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtString;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A section that fails to encode, even with a partial result, must leave the last saved copy untouched. */
class SectionEncodingTest {
    private static final String KEY = "standing";

    // Encodes to "half" but reports an error, as a codec does when one field of a record fails
    private static final Codec<String> PARTIAL = Codec.of(new Encoder<String>() {
        @Override
        public <O> DataResult<O> encode(String input, DynamicOps<O> ops, O prefix) {
            return DataResult.error(() -> "field broke", ops.createString("half"));
        }
    }, Codec.STRING);

    @Test
    void aPartialEncodeKeepsTheLastCopyAndReportsTheError() {
        NbtCompound sections = new NbtCompound();
        sections.put(KEY, NbtString.of("good"));
        List<String> errors = new ArrayList<>();
        assertFalse(SectionEncoding.encodeInto(sections, KEY, PARTIAL, "new", errors::add));
        assertEquals(NbtString.of("good"), sections.get(KEY), "a partial result was written over the saved copy");
        assertEquals(List.of("field broke"), errors);
    }

    @Test
    void aFullEncodeReplacesTheCopy() {
        NbtCompound sections = new NbtCompound();
        sections.put(KEY, NbtString.of("good"));
        List<String> errors = new ArrayList<>();
        assertTrue(SectionEncoding.encodeInto(sections, KEY, Codec.STRING, "new", errors::add));
        assertEquals(NbtString.of("new"), sections.get(KEY));
        assertTrue(errors.isEmpty());
    }
}
