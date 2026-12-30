package net.sevenstars.middleearth.features.world.standing;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.JsonOps;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.Identifier;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The standing book: its caps and what they drop first, and a full save and load round trip with its size. */
class StandingBookTest {
    private static final Identifier GONDOR = Identifier.of("middle-earth", "gondor");

    @Test
    void theNpcCapDropsTheLeastProtectedFirst() {
        StandingBook book = new StandingBook();
        UUID crime = id(1);
        UUID moved = id(2);
        UUID familiar = id(3);
        book.setNpcFlags(crime, StandingBook.FLAG_CRIME);
        book.setNpc(moved, -400);
        book.setFamiliarity(familiar, 80);
        for (int i = 0; book.npcCount() < StandingBook.NPC_CAP; i++)
            book.setFamiliarity(id(1000 + i), 10);
        book.setNpc(id(5000), 50);
        assertEquals(StandingBook.NPC_CAP, book.npcCount());
        assertNotNull(book.npc(crime), "an NPC with a crime record was dropped");
        assertNotNull(book.npc(moved), "an NPC whose standing had moved was dropped");
        assertNotNull(book.npc(familiar), "the most familiar unmoved NPC was dropped before less familiar ones");
        assertNotNull(book.npc(id(5000)), "the new NPC was not stored");
        assertNull(book.npc(id(1000)), "the lowest id among the least familiar should go first");
    }

    @Test
    void protectedEntriesGoOnlyWhenNothingElseIsLeft() {
        StandingBook book = new StandingBook();
        for (int i = 0; i < StandingBook.NPC_CAP; i++)
            book.setNpcFlags(id(i), StandingBook.FLAG_CRIME);
        book.setNpc(id(9000), -10);
        assertEquals(StandingBook.NPC_CAP, book.npcCount());
        assertNotNull(book.npc(id(9000)));
    }

    @Test
    void theSettlementCapKeepsMovedStandingOverUnmoved() {
        StandingBook book = new StandingBook();
        UUID moved = id(7);
        book.setSettlement(moved, 600);
        for (int i = 0; book.settlementCount() < StandingBook.SETTLEMENT_CAP; i++)
            book.setSettlement(id(2000 + i), 5);
        book.setSettlement(id(8000), 30);
        assertEquals(StandingBook.SETTLEMENT_CAP, book.settlementCount());
        assertEquals(600, book.settlement(moved));
        assertEquals(30, book.settlement(id(8000)));
    }

    @Test
    void aFullBookSurvivesSaveAndLoad() throws IOException {
        StandingBook book = full();
        JsonElement json = StandingBook.CODEC.encodeStart(JsonOps.INSTANCE, book).getOrThrow();
        StandingBook back = StandingBook.CODEC.parse(JsonOps.INSTANCE, json).getOrThrow();
        assertEquals(json, StandingBook.CODEC.encodeStart(JsonOps.INSTANCE, back).getOrThrow());
        assertEquals(-321, back.faction(GONDOR));
        assertTrue(back.known(GONDOR));
        assertEquals(StandingBook.NPC_CAP, back.npcCount());
        assertEquals(StandingBook.SETTLEMENT_CAP, back.settlementCount());

        NbtElement nbt = StandingBook.CODEC.encodeStart(NbtOps.INSTANCE, book).getOrThrow();
        NbtCompound wrapper = new NbtCompound();
        wrapper.put("standing", nbt);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        NbtIo.write(wrapper, new DataOutputStream(bytes));
        System.out.println("A full standing book saves to " + bytes.size() + " bytes of uncompressed NBT");
        assertTrue(bytes.size() < 256 * 1024, "a full book is " + bytes.size() + " bytes");
    }

    @Test
    void missingFieldsLoadAsDefaults() {
        StandingBook empty = StandingBook.CODEC.parse(JsonOps.INSTANCE, new JsonObject()).getOrThrow();
        assertEquals(0, empty.npcCount());
        assertEquals(0, empty.faction(GONDOR));
    }

    private static StandingBook full() {
        StandingBook book = new StandingBook();
        book.setFaction(GONDOR, -321);
        book.setKnown(GONDOR, true);
        for (int i = 0; i < StandingBook.NPC_CAP; i++) {
            book.setNpc(id(i), i - 256);
            book.setFamiliarity(id(i), i % 101);
        }
        for (int i = 0; i < StandingBook.SETTLEMENT_CAP; i++)
            book.setSettlement(id(10_000 + i), i + 1);
        return book;
    }

    private static UUID id(int n) {
        return new UUID(0x5354414E44L, n);
    }
}
