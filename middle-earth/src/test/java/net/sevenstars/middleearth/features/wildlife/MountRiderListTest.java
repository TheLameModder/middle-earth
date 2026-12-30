package net.sevenstars.middleearth.features.wildlife;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.sevenstars.middleearth.resources.datas.common.RaceType;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

// A mount_riders file read through its codec: known races kept, unknown names set aside, broken files rejected whole.
class MountRiderListTest {
    private static MountRiderList read(String json) {
        return MountRiderList.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).result().orElse(null);
    }

    @Test
    void aGoodFileGivesItsRaces() {
        MountRiderList riders = read("{\"races\": [\"hobbit\", \"dwarf\"]}");
        assertEquals(List.of(RaceType.HOBBIT, RaceType.DWARF), riders.known());
        assertTrue(riders.unknown().isEmpty());
    }

    @Test
    void anUnknownNameIsSetAside() {
        MountRiderList riders = read("{\"races\": [\"hobbit\", \"oliphaunt\", \"none\"]}");
        assertEquals(List.of(RaceType.HOBBIT), riders.known());
        assertEquals(List.of("oliphaunt", "none"), riders.unknown());
    }

    @Test
    void aMalformedFileIsRejected() {
        for (String broken : List.of("{\"riders\": [\"hobbit\"]}", "[]", "{\"races\": \"hobbit\"}"))
            assertNull(read(broken), broken);
    }

    @Test
    void whatDatagenWritesReadsBack() {
        MountRiderList written = MountRiderList.of(RaceType.HOBBIT, RaceType.DWARF);
        JsonElement json = MountRiderList.CODEC.encodeStart(JsonOps.INSTANCE, written).getOrThrow();
        assertEquals(written, read(json.toString()));
    }
}
