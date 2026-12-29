package net.sevenstars.middleearth.features.generation.gen.structure;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import net.minecraft.world.gen.structure.Structure;

import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.Map;

/**
 * The structures whose JSON sets "middle-earth:bank" (a GroundBank), bound to the server's structure objects. Such a
 * structure banks the ground to its pieces its own way, gets a start box wide enough for every chunk under its bank to
 * see it, and has its surface follow the banked ground. Every other structure keeps GroundBank.DEFAULT and its box.
 */
public final class StructureBank {
    public static final String KEY = "middle-earth:bank";
    // vanilla grows a terrain-adapting start's box by this much
    private static final int VANILLA_EXPANSION = 12;

    private static volatile Map<Identifier, GroundBank> loaded = Map.of();
    private static volatile Map<Structure, GroundBank> bound = Map.of();

    private StructureBank() {}

    /** binds the loaded banks before any chunk is made, and again after a reload */
    public static void register() {
        ServerLifecycleEvents.SERVER_STARTING.register(StructureBank::bind);
        ServerLifecycleEvents.END_DATA_PACK_RELOAD.register((server, resources, success) -> bind(server));
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> bound = Map.of());
    }

    static void loaded(Map<Identifier, GroundBank> banks) {
        loaded = Map.copyOf(banks);
    }

    private static void bind(MinecraftServer server) {
        Registry<Structure> structures = server.getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE);
        Map<Structure, GroundBank> next = new IdentityHashMap<>();
        loaded.forEach((id, bank) -> structures.getOptionalValue(id).ifPresent(structure -> next.put(structure, bank)));
        bound = next.isEmpty() ? Map.of() : Collections.unmodifiableMap(next);
    }

    /** the structure's own bank, or null when it keeps the default */
    public static GroundBank of(Structure structure) {
        return bound.get(structure);
    }

    /** the start box vanilla grew for terrain adaptation, grown on to the structure's bank reach */
    public static BlockBox expand(Structure structure, BlockBox expanded) {
        GroundBank bank = bound.get(structure);
        return bank == null || bank.reach() <= VANILLA_EXPANSION ? expanded : expanded.expand(bank.reach() - VANILLA_EXPANSION);
    }
}
