package net.sevenstars.middleearth.datageneration.providers.dynamic;

import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricDynamicRegistryProvider;
import net.minecraft.item.equipment.trim.ArmorTrimMaterial;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;

import net.sevenstars.middleearth.item.utils.SmithingTrimMaterialsME;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Data generation for the trim materials added since the mod's first metals, from SmithingTrimMaterialsME's
 * bootstrap. The earlier materials keep their own files.
 */
public class TrimMaterialProvider extends FabricDynamicRegistryProvider {
    private static final List<RegistryKey<ArmorTrimMaterial>> WRITTEN = List.of(SmithingTrimMaterialsME.BRASS,
        SmithingTrimMaterialsME.THIKIL_MAHALUL, SmithingTrimMaterialsME.ZINC);

    public TrimMaterialProvider(FabricDataOutput output, CompletableFuture<RegistryWrapper.WrapperLookup> registries) {
        super(output, registries);
    }

    @Override
    protected void configure(RegistryWrapper.WrapperLookup registries, Entries entries) {
        RegistryWrapper.Impl<ArmorTrimMaterial> materials = registries.getOrThrow(RegistryKeys.TRIM_MATERIAL);
        WRITTEN.forEach(key -> entries.add(materials, key));
    }

    @Override
    public String getName() {
        return "Trim materials";
    }
}
