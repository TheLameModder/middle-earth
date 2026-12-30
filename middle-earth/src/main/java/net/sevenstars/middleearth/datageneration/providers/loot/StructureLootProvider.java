package net.sevenstars.middleearth.datageneration.providers.loot;

import net.fabricmc.fabric.api.datagen.v1.FabricDataGenerator;
import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.SimpleFabricLootTableProvider;
import net.minecraft.loot.LootTable;
import net.minecraft.loot.context.LootContextTypes;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.context.ContextType;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;

/**
 * The loot tables of our structures, ruins, remains, digs and creatures, one provider per loot context type. Each
 * content class adds its tables of that type; the tables themselves live in those classes.
 */
public final class StructureLootProvider extends SimpleFabricLootTableProvider {
    /** Adds one group's tables of the provider's type. */
    @FunctionalInterface
    interface Tables {
        void addTo(LootKit kit, BiConsumer<RegistryKey<LootTable>, LootTable.Builder> out);
    }

    private final CompletableFuture<RegistryWrapper.WrapperLookup> registries;
    private final String name;
    private final List<Tables> groups;

    private StructureLootProvider(FabricDataOutput output, CompletableFuture<RegistryWrapper.WrapperLookup> registries,
                                  ContextType type, String name, List<Tables> groups) {
        super(output, registries, type);
        this.registries = registries;
        this.name = name;
        this.groups = groups;
    }

    /** Registers the providers; a separate name each, as the block loot provider shares the base name scheme. */
    public static void addTo(FabricDataGenerator.Pack pack) {
        add(pack, LootContextTypes.CHEST, "chest", List.of(HimringLoot::chests, StructureLoot::chests, RingLoreLoot::chests));
        add(pack, LootContextTypes.GENERIC, "generic", List.of(HimringLoot::generic, StructureLoot::generic));
        add(pack, LootContextTypes.EMPTY, "remains", List.of(RemainsLoot::remains));
        add(pack, LootContextTypes.ARCHAEOLOGY, "archaeology", List.of(ArchaeologyLoot::digs));
        add(pack, LootContextTypes.ENTITY, "entity", List.of(CreatureLoot::entities));
        add(pack, LootContextTypes.GIFT, "gift", List.of(CreatureLoot::gifts));
    }

    private static void add(FabricDataGenerator.Pack pack, ContextType type, String label, List<Tables> groups) {
        pack.addProvider((FabricDataOutput output, CompletableFuture<RegistryWrapper.WrapperLookup> registries) ->
                new StructureLootProvider(output, registries, type, "Middle-earth " + label + " loot tables", groups));
    }

    @Override
    public void accept(BiConsumer<RegistryKey<LootTable>, LootTable.Builder> out) {
        // the run calls this once the registries are ready
        LootKit kit = new LootKit(registries.join());
        for (Tables group : groups) group.addTo(kit, out);
    }

    @Override
    public String getName() {
        return name;
    }
}
