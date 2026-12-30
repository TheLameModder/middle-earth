package net.sevenstars.middleearth.features.npcs.relations;

import net.minecraft.util.Identifier;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.UUID;

/**
 * One NPC's remembered answer for up to 8 players, each with the player's standing stamp when it was worked out. A
 * lookup with the same stamp returns it without allocating; a new stamp means work it out again. With 8 players
 * already held, the oldest stamp is replaced. The whole cache empties if the NPC's faction or settlement changes.
 * Server thread only.
 */
public final class StandingCache {
    public static final int SIZE = 8;

    private final UUID[] players = new UUID[SIZE];
    private final long[] stamps = new long[SIZE];
    private final Relation[] answers = new Relation[SIZE];
    private @Nullable Identifier faction;
    private @Nullable UUID settlement;

    /** The held answer, or null if there is none for this stamp. */
    public @Nullable Relation get(UUID player, long stamp, @Nullable Identifier npcFaction, @Nullable UUID npcSettlement) {
        if (!Objects.equals(faction, npcFaction) || !Objects.equals(settlement, npcSettlement)) {
            clear();
            faction = npcFaction;
            settlement = npcSettlement;
            return null;
        }
        for (int i = 0; i < SIZE; i++) {
            if (stamps[i] == stamp && player.equals(players[i]))
                return answers[i];
        }
        return null;
    }

    public void put(UUID player, long stamp, Relation answer) {
        int slot = -1;
        for (int i = 0; i < SIZE && slot < 0; i++) {
            if (player.equals(players[i]))
                slot = i;
        }
        if (slot < 0)
            slot = oldest();
        players[slot] = player;
        stamps[slot] = stamp;
        answers[slot] = answer;
    }

    public void forget(UUID player) {
        for (int i = 0; i < SIZE; i++) {
            if (player.equals(players[i]))
                empty(i);
        }
    }

    public void clear() {
        for (int i = 0; i < SIZE; i++)
            empty(i);
    }

    public int held() {
        int count = 0;
        for (UUID player : players) {
            if (player != null)
                count++;
        }
        return count;
    }

    private int oldest() {
        int slot = 0;
        for (int i = 0; i < SIZE; i++) {
            if (players[i] == null)
                return i;
            if (stamps[i] < stamps[slot])
                slot = i;
        }
        return slot;
    }

    private void empty(int i) {
        players[i] = null;
        stamps[i] = 0;
        answers[i] = null;
    }
}
