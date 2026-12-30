package net.sevenstars.middleearth.client.appearance;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class HeightUnitsTest {
    @Test
    void heightsShowInBlocksToTwoPlaces() {
        assertEquals("1.80", HeightUnits.blocks(1F), "a body at scale 1");
        assertEquals("1.99", HeightUnits.blocks(1.105F), "the tallest elf");
        assertEquals("1.12", HeightUnits.blocks(0.62F), "the shortest hobbit");
    }
}
