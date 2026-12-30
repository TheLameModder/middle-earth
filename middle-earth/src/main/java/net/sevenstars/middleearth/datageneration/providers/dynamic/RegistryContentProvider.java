package net.sevenstars.middleearth.datageneration.providers.dynamic;

import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricDynamicRegistryProvider;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryWrapper;

import java.util.concurrent.CompletableFuture;

/**
 * Data generation for every entry a dynamic registry's bootstrap registers, one file each under the registry's own
 * folder. One class serves any registry whose provider would do nothing more than that.
 */
public class RegistryContentProvider<T> extends FabricDynamicRegistryProvider {
    private final RegistryKey<Registry<T>> key;

    public RegistryContentProvider(FabricDataOutput output, CompletableFuture<RegistryWrapper.WrapperLookup> registriesFuture,
                                   RegistryKey<Registry<T>> key) {
        super(output, registriesFuture);
        this.key = key;
    }

    @Override
    protected void configure(RegistryWrapper.WrapperLookup registries, Entries entries) {
        entries.addAll(registries.getOrThrow(key));
    }

    @Override
    public String getName() {
        return key.getValue().getPath();
    }
}
