package net.sevenstars.middleearth.datageneration.providers;

import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricAdvancementProvider;
import net.minecraft.advancement.AdvancementEntry;
import net.minecraft.registry.RegistryWrapper;

import net.sevenstars.middleearth.item.items.rings.datagen.RingLoreAdvancements;
import net.sevenstars.middleearth.recipe.lapidary.datagen.LapidaryAdvancements;

import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;

/** Data generation for the mod's own advancement tabs: lapidary study and ring lore. */
public class AdvancementProvider extends FabricAdvancementProvider {
    public AdvancementProvider(FabricDataOutput output, CompletableFuture<RegistryWrapper.WrapperLookup> registries) {
        super(output, registries);
    }

    @Override
    public void generateAdvancement(RegistryWrapper.WrapperLookup registries, Consumer<AdvancementEntry> exporter) {
        LapidaryAdvancements.generate(registries, exporter);
        RingLoreAdvancements.generate(registries, exporter);
    }
}
