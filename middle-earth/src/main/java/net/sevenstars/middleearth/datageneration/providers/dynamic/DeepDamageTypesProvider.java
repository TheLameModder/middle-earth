package net.sevenstars.middleearth.datageneration.providers.dynamic;

import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricDynamicRegistryProvider;
import net.minecraft.entity.damage.DamageType;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryWrapper;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.deepcreatures.DeepCreatures;

import java.util.List;
import java.util.concurrent.CompletableFuture;

/** The deep creatures' damage types, one per creature, each with its own death message. */
public class DeepDamageTypesProvider extends FabricDynamicRegistryProvider {
    private static final float EXHAUSTION = 0.1F;

    public DeepDamageTypesProvider(FabricDataOutput output, CompletableFuture<RegistryWrapper.WrapperLookup> registriesFuture) {
        super(output, registriesFuture);
    }

    @Override
    protected void configure(RegistryWrapper.WrapperLookup registries, Entries entries) {
        for (RegistryKey<DamageType> key : List.of(DeepCreatures.FREAR_DAMAGE, DeepCreatures.ISOPOD_DAMAGE, DeepCreatures.KRAKEN_DAMAGE,
                DeepCreatures.SILENT_ONE_DAMAGE)) {
            entries.add(key, new DamageType(key.getValue().toTranslationKey(), EXHAUSTION));
        }
    }

    @Override
    public String getName() {
        return MiddleEarth.MOD_ID + " deep damage types";
    }
}
