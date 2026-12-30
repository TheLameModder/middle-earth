package net.sevenstars.middleearth.gui.appearance;

import net.sevenstars.middleearth.client.appearance.HeightUnits;
import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The appearance preview's fit, with the shipped window and room. RACES is each playable race's player height range
// (AppearanceOptions.playerHeightRange over both bodies) from the race data; keep it in step when a race's scale changes.
class PreviewFitTest {
    private static final int WINDOW = 140;
    private static final int FOOT_GAP = 5;
    private static final int ROOM = WINDOW - FOOT_GAP - 14;
    private static final float TALLEST = 1.105F;
    private static final float SHORTEST = 0.62F;
    private static final float[] CURRENT = {0.62F, 0.81F, 1F, 1.105F, 1.3F};
    private static final Map<String, float[]> RACES = Map.of(
            "dwarf", new float[]{0.73F, 0.847F},
            "elf", new float[]{0.974F, 1.105F},
            "goblin", new float[]{0.734F, 0.847F},
            "hobbit", new float[]{0.62F, 0.68F},
            "human", new float[]{0.903F, 1.072F},
            "orc", new float[]{0.847F, 0.96F},
            "snaga", new float[]{0.677F, 0.79F},
            "uruk", new float[]{0.96F, 1.072F});
    private static final double EPSILON = 1e-3;

    // How tall the body is drawn, in pixels, and how far below the window's middle its feet fall
    private static float drawn(float shown, float current) {
        float rendered = current * HeightUnits.BLOCKS_AT_SCALE_ONE;
        return PreviewFit.pixelsPerBlock(shown, TALLEST, rendered, ROOM) * rendered;
    }

    private static float feet(float shown, float current) {
        float scale = PreviewFit.pixelsPerBlock(shown, TALLEST, current * HeightUnits.BLOCKS_AT_SCALE_ONE, ROOM);
        return PreviewFit.lift(scale, WINDOW, FOOT_GAP) * scale;
    }

    @Test
    void theTallestRaceFillsTheRoomAndNoMore() {
        for (float current : CURRENT)
            assertEquals(ROOM, drawn(TALLEST, current), EPSILON, "the tallest fills the room, whatever the player's size now");
        assertEquals(ROOM, drawn(TALLEST * 1.2F, 1F), EPSILON, "anyone taller still fits");
    }

    @Test
    void theShortestRaceIsDrawnInProportion() {
        for (float current : CURRENT) {
            float body = drawn(SHORTEST, current);
            assertEquals(ROOM * SHORTEST / TALLEST, body, EPSILON, "the shortest is drawn in proportion");
            assertTrue(body > 0 && body < ROOM, "and inside the window");
        }
    }

    @Test
    void everyoneStandsOnTheSameLine() {
        for (float current : CURRENT) {
            assertEquals(WINDOW / 2F - FOOT_GAP, feet(TALLEST, current), EPSILON, "the tallest's feet");
            assertEquals(WINDOW / 2F - FOOT_GAP, feet(SHORTEST, current), EPSILON, "the shortest's feet");
        }
    }

    @Test
    void withNoTallestKnownTheBodyFillsTheRoom() {
        assertEquals(ROOM, PreviewFit.pixelsPerBlock(1F, 0, 1.8F, ROOM) * 1.8F, EPSILON);
    }

    @Test
    void everyRaceFitsAtItsTallestAndShortest() {
        float tallest = 0;
        for (float[] range : RACES.values())
            tallest = Math.max(tallest, range[1]);
        assertEquals(TALLEST, tallest, EPSILON, "the tallest race sets the scale");
        for (Map.Entry<String, float[]> race : RACES.entrySet()) {
            for (float shown : race.getValue()) {
                for (float current : CURRENT) {
                    float body = drawn(shown, current);
                    assertTrue(body > 0 && body <= ROOM + EPSILON, race.getKey() + " at " + shown + " fits the window: " + body);
                    assertEquals(ROOM * shown / TALLEST, body, EPSILON, race.getKey() + " is drawn in proportion");
                    assertEquals(WINDOW / 2F - FOOT_GAP, feet(shown, current), EPSILON, race.getKey() + " stands on the line");
                }
            }
        }
    }
}
