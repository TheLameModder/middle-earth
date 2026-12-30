package net.sevenstars.middleearth.datageneration.providers.dynamic;

import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricDynamicRegistryProvider;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryBuilder;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.datageneration.content.FactionTradeEntries;
import net.sevenstars.middleearth.datageneration.content.ItemValueEntries;
import net.sevenstars.middleearth.datageneration.content.JobOutputEntries;
import net.sevenstars.middleearth.datageneration.content.NameFilterEntries;
import net.sevenstars.middleearth.datageneration.content.SettlementTypeEntries;
import net.sevenstars.middleearth.datageneration.content.StandingEntries;
import net.sevenstars.middleearth.features.world.registry.WorldRegistries;
import net.sevenstars.middleearth.features.world.settlement.SettlementRules;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/** Settlement and economy data: settlement types and rules, each job's daily output, faction trade, item values, the name filter, and the standing rules and faction standing. */
public class SettlementDataProvider extends FabricDynamicRegistryProvider {
    public SettlementDataProvider(FabricDataOutput output, CompletableFuture<RegistryWrapper.WrapperLookup> registriesFuture) {
        super(output, registriesFuture);
    }

    public static void bootstrap(RegistryBuilder builder) {
        add(builder, WorldRegistries.SETTLEMENT_TYPE, SettlementTypeEntries::entries);
        add(builder, WorldRegistries.SETTLEMENT_RULES, () -> Map.of(SettlementRules.DEFAULT_ID, SettlementRules.DEFAULT));
        add(builder, WorldRegistries.JOB_OUTPUT, JobOutputEntries::entries);
        add(builder, WorldRegistries.FACTION_TRADE, FactionTradeEntries::entries);
        add(builder, WorldRegistries.ITEM_VALUE, ItemValueEntries::entries);
        add(builder, WorldRegistries.NAME_FILTER, NameFilterEntries::entries);
        add(builder, WorldRegistries.STANDING_RULES, StandingEntries::rules);
        add(builder, WorldRegistries.FACTION_STANDING, StandingEntries::factions);
    }

    private static <T> void add(RegistryBuilder builder, RegistryKey<Registry<T>> registry, Supplier<Map<Identifier, T>> values) {
        builder.addRegistry(registry, context -> values.get().forEach((id, value) -> context.register(RegistryKey.of(registry, id), value)));
    }

    @Override
    protected void configure(RegistryWrapper.WrapperLookup registries, Entries entries) {
        write(registries, entries, WorldRegistries.SETTLEMENT_TYPE);
        write(registries, entries, WorldRegistries.SETTLEMENT_RULES);
        write(registries, entries, WorldRegistries.JOB_OUTPUT);
        write(registries, entries, WorldRegistries.FACTION_TRADE);
        write(registries, entries, WorldRegistries.ITEM_VALUE);
        write(registries, entries, WorldRegistries.NAME_FILTER);
        write(registries, entries, WorldRegistries.STANDING_RULES);
        write(registries, entries, WorldRegistries.FACTION_STANDING);
    }

    private static <T> void write(RegistryWrapper.WrapperLookup registries, Entries entries, RegistryKey<Registry<T>> registry) {
        entries.addAll(registries.getOrThrow(registry));
    }

    @Override
    public String getName() {
        return MiddleEarth.MOD_ID + " settlement data";
    }
}
