package net.sevenstars.middleearth.features.world.placed;

import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The placed-block planes and records: packing, the list/bitset switch and its hysteresis, size bounds and saving.
class PlacedPlaneTest {
    @Test
    void everyPositionPacksAndUnpacks() {
        PlacedPlane plane = new PlacedPlane();
        for (int y = 0; y < 16; y++)
            for (int z = 0; z < 16; z++)
                for (int x = 0; x < 16; x++) assertTrue(plane.set(PlacedPlane.index(x, y, z)), "each position is new once");
        assertEquals(PlacedPlane.BLOCKS, plane.size());
        assertEquals(PlacedPlane.index(1, 2, 3), PlacedPlane.index(17, -14, 35), "only the low four bits of each axis count");
        for (int i = 0; i < PlacedPlane.BLOCKS; i++) assertTrue(plane.get(i));
    }

    @Test
    void switchesFormsWithHysteresis() {
        PlacedPlane plane = new PlacedPlane();
        for (int i = 0; i < PlacedPlane.TO_DENSE; i++) plane.set(i * 7 % PlacedPlane.BLOCKS);
        assertFalse(plane.isDense(), "256 entries stay a list");
        plane.set(4095);
        assertTrue(plane.isDense(), "the 257th makes a bitset");
        for (int i = 0; i < PlacedPlane.TO_DENSE - PlacedPlane.TO_SPARSE; i++) plane.clear(i * 7 % PlacedPlane.BLOCKS);
        assertTrue(plane.isDense(), "falling back under 257 doesn't flip it straight back");
        plane.clear(4095);
        assertFalse(plane.isDense(), "128 entries go back to a list");
        assertEquals(PlacedPlane.TO_SPARSE, plane.size());
    }

    @Test
    void neverPassesHalfAKilobyte() {
        PlacedPlane plane = new PlacedPlane();
        Random random = new Random(3);
        for (int i = 0; i < 20_000; i++) {
            int index = random.nextInt(PlacedPlane.BLOCKS);
            if (random.nextBoolean()) plane.set(index);
            else plane.clear(index);
            assertTrue(plane.bytes() <= 512, "a plane is at most 512 bytes");
        }
    }

    @Test
    void setAndClearReportChanges() {
        PlacedPlane plane = new PlacedPlane();
        assertTrue(plane.set(5));
        assertFalse(plane.set(5), "setting twice changes nothing");
        assertTrue(plane.clear(5));
        assertFalse(plane.clear(5), "clearing twice changes nothing");
        assertTrue(plane.isEmpty());
    }

    @Test
    void planesSaveInBothForms() {
        for (int count : new int[] {0, 1, 3, 200, 300, 4096}) {
            PlacedPlane plane = new PlacedPlane();
            for (int i = 0; i < count; i++) plane.set(i * 13 % PlacedPlane.BLOCKS);
            PlacedPlane back = roundTrip(PlacedPlane.CODEC, plane);
            assertEquals(plane.size(), back.size(), count + " entries survive saving");
            assertEquals(plane.isDense(), back.isDense());
            for (int i = 0; i < PlacedPlane.BLOCKS; i++) assertEquals(plane.get(i), back.get(i));
        }
    }

    @Test
    void recordsSaveAndDropEmptySections() {
        PlacedRecord record = new PlacedRecord();
        record.set(PlacedBy.PLAYER, -4, 10);
        record.set(PlacedBy.SETTLEMENT, 7, 4095);
        record.set(PlacedBy.PLAYER, 7, 0);
        PlacedRecord back = roundTrip(PlacedRecord.CODEC, record);
        assertTrue(back.get(PlacedBy.PLAYER, -4, 10));
        assertTrue(back.get(PlacedBy.SETTLEMENT, 7, 4095));
        assertFalse(back.get(PlacedBy.SETTLEMENT, 7, 0), "the planes stay apart");
        back.clear(PlacedBy.PLAYER, -4, 10);
        back.clear(PlacedBy.SETTLEMENT, 7, 4095);
        back.clear(PlacedBy.PLAYER, 7, 0);
        assertTrue(back.isEmpty(), "a record with nothing left is empty");
    }

    private static <T> T roundTrip(Codec<T> codec, T value) {
        return codec.parse(JsonOps.INSTANCE, codec.encodeStart(JsonOps.INSTANCE, value).getOrThrow()).getOrThrow();
    }
}
