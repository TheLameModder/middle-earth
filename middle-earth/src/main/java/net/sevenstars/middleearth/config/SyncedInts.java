package net.sevenstars.middleearth.config;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

/**
 * Config values the server sends to its players, each under its config key. Sending them by name rather than by
 * position means a client on a slightly different version takes the values it knows, keeps its own for the ones the
 * server didn't send, and ignores the ones it doesn't have. A key can only be added once.
 */
public final class SyncedInts {
    private record Entry(IntSupplier get, IntConsumer set) {
    }

    private final Map<String, Entry> entries = new LinkedHashMap<>();

    /** Adds a value under its key; a key added twice is a mistake in the table and throws. */
    public SyncedInts add(String key, IntSupplier get, IntConsumer set) {
        if (entries.putIfAbsent(key, new Entry(get, set)) != null) {
            throw new IllegalArgumentException("synced config key added twice: " + key);
        }
        return this;
    }

    /** A flag, sent as 0 or 1. */
    public SyncedInts addFlag(String key, BooleanSupplier get, Consumer<Boolean> set) {
        return add(key, () -> get.getAsBoolean() ? 1 : 0, v -> set.accept(v != 0));
    }

    /** Every value now, by key, in the order they were added. */
    public Map<String, Integer> snapshot() {
        Map<String, Integer> out = new LinkedHashMap<>();
        entries.forEach((key, entry) -> out.put(key, entry.get().getAsInt()));
        return out;
    }

    /** Takes the values whose keys are known and leaves the rest; returns how many were taken. */
    public int apply(Map<String, Integer> values) {
        int taken = 0;
        for (Map.Entry<String, Integer> value : values.entrySet()) {
            Entry entry = entries.get(value.getKey());
            if (entry == null || value.getValue() == null) continue;
            entry.set().accept(value.getValue());
            taken++;
        }
        return taken;
    }

    /** The keys, in the order they were added. */
    public Set<String> keys() {
        return Collections.unmodifiableSet(entries.keySet());
    }
}
