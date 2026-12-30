package net.sevenstars.middleearth.features.world.structure;

import net.minecraft.util.Identifier;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DoorProfilesTest {
    private static final Identifier BREWERY = Identifier.of("middle-earth", "longbeards/rooms/brewery");

    private static Identifier id(String path) {
        return Identifier.of("middle-earth", path);
    }

    @Test
    void aCopyReadsAsItsSource() {
        for (String profile : new String[]{"h6", "h4", "h2"}) {
            assertEquals(BREWERY, DoorProfiles.base(id("longbeards/rooms/brewery_" + profile)));
            assertEquals(Optional.of(profile), DoorProfiles.profile(id("longbeards/rooms/brewery_" + profile)));
        }
    }

    @Test
    void anythingElseIsItsOwnBase() {
        assertEquals(BREWERY, DoorProfiles.base(BREWERY));
        assertEquals(id("longbeards/rooms/brewery_h3"), DoorProfiles.base(id("longbeards/rooms/brewery_h3")));
        assertEquals(id("longbeards/rooms/brewery_h66"), DoorProfiles.base(id("longbeards/rooms/brewery_h66")));
        assertEquals(Optional.empty(), DoorProfiles.profile(id("longbeards/rooms")));
    }

    @Test
    void aRoomJoinsAJigsawAsTheCopyForItsProfile() {
        assertEquals(id("longbeards/rooms/brewery_h6"), DoorProfiles.variant(BREWERY, id("longbeards/rooms_h6")));
        assertEquals(id("longbeards/rooms/brewery_h4"), DoorProfiles.variant(BREWERY, id("longbeards/rooms_h4")));
        assertEquals(id("longbeards/rooms/brewery_h2"), DoorProfiles.variant(BREWERY, id("longbeards/rooms_h2")));
        assertEquals(id("longbeards/rooms/brewery_h2"), DoorProfiles.variant(id("longbeards/rooms/brewery_h6"), id("longbeards/rooms_h2")));
    }

    @Test
    void aJigsawWithNoProfileTakesTheSource() {
        assertEquals(BREWERY, DoorProfiles.variant(BREWERY, id("longbeards/rooms")));
        assertEquals(BREWERY, DoorProfiles.variant(id("longbeards/rooms/brewery_h4"), id("longbeards/rooms")));
    }
}
