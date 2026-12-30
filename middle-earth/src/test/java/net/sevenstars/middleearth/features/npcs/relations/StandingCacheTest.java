package net.sevenstars.middleearth.features.npcs.relations;

import net.minecraft.util.Identifier;
import org.junit.jupiter.api.Assumptions;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * An NPC's standing cache: a hit needs the same stamp, the oldest stamp goes when full, a player can be forgotten, and
 * a change of the NPC's faction or settlement empties it. The timing check runs only with -Dmiddleearth.bench=true.
 */
class StandingCacheTest {
    private static final Identifier GONDOR = Identifier.of("middle-earth", "gondor");
    private static final Identifier MORDOR = Identifier.of("middle-earth", "mordor");
    private static final UUID TOWN = new UUID(7, 7);

    @Test
    void aHitNeedsTheSameStamp() {
        StandingCache cache = new StandingCache();
        UUID player = new UUID(1, 1);
        assertNull(cache.get(player, 5, GONDOR, TOWN));
        cache.put(player, 5, Relation.FRIEND);
        assertEquals(Relation.FRIEND, cache.get(player, 5, GONDOR, TOWN));
        assertNull(cache.get(player, 6, GONDOR, TOWN), "a new stamp is a miss");
        cache.put(player, 6, Relation.ENEMY);
        assertEquals(Relation.ENEMY, cache.get(player, 6, GONDOR, TOWN));
        assertEquals(1, cache.held(), "a player takes one slot");
    }

    @Test
    void aFullCacheReplacesTheOldestStamp() {
        StandingCache cache = new StandingCache();
        cache.get(new UUID(0, 0), 1, GONDOR, null);
        for (int i = 0; i < StandingCache.SIZE; i++)
            cache.put(new UUID(2, i), 10 + i, Relation.NEUTRAL);
        cache.put(new UUID(3, 0), 100, Relation.ENEMY);
        assertEquals(StandingCache.SIZE, cache.held());
        assertNull(cache.get(new UUID(2, 0), 10, GONDOR, null), "the oldest stamp should have gone");
        assertEquals(Relation.NEUTRAL, cache.get(new UUID(2, 1), 11, GONDOR, null));
        assertEquals(Relation.ENEMY, cache.get(new UUID(3, 0), 100, GONDOR, null));
    }

    @Test
    void forgettingAndFactionOrSettlementChangesEmptyIt() {
        StandingCache cache = new StandingCache();
        UUID player = new UUID(1, 2);
        cache.get(player, 1, GONDOR, TOWN);
        cache.put(player, 1, Relation.FRIEND);
        cache.forget(player);
        assertNull(cache.get(player, 1, GONDOR, TOWN));
        cache.put(player, 1, Relation.FRIEND);
        assertNull(cache.get(player, 1, MORDOR, TOWN), "a faction change should empty the cache");
        cache.put(player, 1, Relation.ENEMY);
        assertNull(cache.get(player, 1, MORDOR, null), "a settlement change should empty the cache");
        assertEquals(0, cache.held());
    }

    @Test
    void aHitIsUnderItsBudget() {
        Assumptions.assumeTrue(Boolean.getBoolean("middleearth.bench"), "timing runs only when asked");
        StandingCache cache = new StandingCache();
        UUID[] players = new UUID[StandingCache.SIZE];
        for (int i = 0; i < players.length; i++) {
            players[i] = UUID.randomUUID();
            cache.get(players[i], 1, GONDOR, TOWN);
            cache.put(players[i], 1, Relation.NEUTRAL);
        }
        int rounds = 5_000_000;
        int hits = 0;
        for (int warm = 0; warm < 2; warm++) {
            long start = System.nanoTime();
            for (int i = 0; i < rounds; i++) {
                if (cache.get(players[i & 7], 1, GONDOR, TOWN) != null)
                    hits++;
            }
            double nanos = (System.nanoTime() - start) / (double) rounds;
            if (warm == 1) {
                System.out.printf("Standing cache hit: %.1f ns%n", nanos);
                assertTrue(nanos < 200, "hit took " + nanos + " ns");
            }
        }
        assertEquals(2 * rounds, hits);
    }
}
