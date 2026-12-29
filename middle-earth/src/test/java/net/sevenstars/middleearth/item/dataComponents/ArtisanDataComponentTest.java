package net.sevenstars.middleearth.item.dataComponents;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.util.Uuids;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

/**
 * The maker stamp saves and loads unchanged, with or without an id; a stamp missing its fields, and the old forms (a
 * bare id, or a map holding only one), load as a blank stamp without failing.
 */
class ArtisanDataComponentTest {
    @Test
    void aStampRoundTrips() {
        ArtisanDataComponent stamp = new ArtisanDataComponent("Borin", Optional.of(UUID.fromString("1c0ffee0-0000-4000-8000-000000000001")));
        assertEquals(stamp, roundTrip(stamp));
        ArtisanDataComponent nameOnly = new ArtisanDataComponent("Borin", Optional.empty());
        assertEquals(nameOnly, roundTrip(nameOnly));
    }

    @Test
    void aStampWithoutItsFieldsLoadsEmpty() {
        ArtisanDataComponent loaded = ArtisanDataComponent.CODEC.parse(JsonOps.INSTANCE, new JsonObject()).getOrThrow();
        assertEquals(new ArtisanDataComponent("", Optional.empty()), loaded);
    }

    @Test
    void oldIdOnlyStampsLoadBlank() {
        UUID id = UUID.fromString("1c0ffee0-0000-4000-8000-000000000002");
        var bare = Uuids.CODEC.encodeStart(JsonOps.INSTANCE, id).getOrThrow();
        assertEquals(ArtisanDataComponent.BLANK, ArtisanDataComponent.CODEC.parse(JsonOps.INSTANCE, bare).getOrThrow());
        JsonObject oldMap = new JsonObject();
        oldMap.add("uuid", bare);
        assertEquals(ArtisanDataComponent.BLANK, ArtisanDataComponent.CODEC.parse(JsonOps.INSTANCE, oldMap).getOrThrow());
    }

    private static ArtisanDataComponent roundTrip(ArtisanDataComponent stamp) {
        var saved = ArtisanDataComponent.CODEC.encodeStart(JsonOps.INSTANCE, stamp).getOrThrow();
        return ArtisanDataComponent.CODEC.parse(JsonOps.INSTANCE, saved).getOrThrow();
    }
}
