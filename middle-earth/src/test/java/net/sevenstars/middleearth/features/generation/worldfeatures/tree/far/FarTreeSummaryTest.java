package net.sevenstars.middleearth.features.generation.worldfeatures.tree.far;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * The packed far tree summary: it reads back as written, it is clamped to what it can hold, and it stays small.
 */
class FarTreeSummaryTest {
    @Test
    void readsBackAsWritten() {
        FarTreeSummary s = FarTreeSummary.of(3, 14, -12, 41, 9, 6, -2, 5, 3170);
        ByteBuf buf = Unpooled.buffer();
        s.write(buf);
        assertEquals(s, FarTreeSummary.read(buf));
        assertEquals(0, buf.readableBytes());
    }

    @Test
    void clampsWhatItCannotHold() {
        FarTreeSummary s = FarTreeSummary.of(17, -1, 40000, 300, -4, 999, -20, 20, -5);
        assertEquals(new FarTreeSummary(1, 15, Short.MAX_VALUE, 255, 0, 255, -FarTreeSummary.MAX_LEAN, FarTreeSummary.MAX_LEAN, 0), s);
    }

    @Test
    void isAboutNineBytes() {
        ByteBuf buf = Unpooled.buffer();
        FarTreeSummary.of(0, 0, 70, 20, 6, 4, 0, 0, 3000).write(buf);
        assertEquals(9, buf.readableBytes());
    }
}
