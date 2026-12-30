package net.sevenstars.middleearth.features.world.settlement;

import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayDeque;
import java.util.Iterator;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.function.BiConsumer;
import java.util.function.Function;

/**
 * Deaths whose settlement couldn't be told yet, because the chunk its structure starts in wasn't loaded. They are
 * tried again every few seconds. One that is still unknown after a day, or that a full queue pushes out, is settled
 * with the record its first lookup found by id, if it found one, so its place opens again rather than staying filled.
 * The queue is capped so a stuck area can't grow it. Not saved: a death still waiting when the server stops is not
 * counted. Server thread only.
 */
final class StaffingRetries {
    static final int CAP = 256;
    static final int RETRY_TICKS = 20 * 10;
    static final long GIVE_UP_TICKS = 24_000;

    record Pending(BlockPos home, String key, @Nullable UUID likely, long since) {}

    private final ArrayDeque<Pending> pending = new ArrayDeque<>();
    private long nextTry;

    /** false when the queue is full and the oldest entry made way for this one; that entry goes to dropped. */
    boolean add(BlockPos home, String key, @Nullable UUID likely, long now, Consumer<Pending> dropped) {
        boolean room = pending.size() < CAP;
        if (!room)
            dropped.accept(pending.pollFirst());
        pending.addLast(new Pending(home.toImmutable(), key, likely, now));
        return room;
    }

    /** Tries each waiting death once the retry time comes round; settled ones go to apply, ones given up to dropped. */
    void retry(long now, Function<BlockPos, SettlementLookup.Result> lookup, BiConsumer<SettlementLookup.Result, Pending> apply,
               Consumer<Pending> dropped) {
        if (pending.isEmpty() || now < nextTry)
            return;
        nextTry = now + RETRY_TICKS;
        Iterator<Pending> it = pending.iterator();
        while (it.hasNext()) {
            Pending entry = it.next();
            SettlementLookup.Result result = lookup.apply(entry.home());
            if (result.known()) {
                apply.accept(result, entry);
                it.remove();
            } else if (now - entry.since() > GIVE_UP_TICKS) {
                dropped.accept(entry);
                it.remove();
            }
        }
    }

    int size() {
        return pending.size();
    }

    void clear() {
        pending.clear();
        nextTry = 0;
    }
}
