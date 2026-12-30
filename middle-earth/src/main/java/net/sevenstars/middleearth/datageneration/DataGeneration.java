package net.sevenstars.middleearth.datageneration;

import net.sevenstars.middleearth.datageneration.providers.TongsHoldsProvider;
import net.sevenstars.middleearth.datageneration.providers.dynamic.TrimMaterialProvider;
import net.sevenstars.middleearth.datageneration.providers.AdvancementProvider;
import net.sevenstars.middleearth.features.artisan.datagen.ArtisanTableArmorRecipeProvider;
import net.sevenstars.middleearth.features.artisan.datagen.ArtisanTableGenericArmorRecipeProvider;
import net.sevenstars.middleearth.features.artisan.datagen.ArtisanTableHandheldRecipeProvider;

import net.sevenstars.middleearth.features.inscription.datagen.InscriptionRecipeProvider;
import net.sevenstars.middleearth.features.storage.goods.datagen.GoodsSpriteListProvider;
import net.sevenstars.middleearth.datageneration.providers.loot.StructureLootProvider;
import net.sevenstars.middleearth.datageneration.providers.tags.StructureBiomeTagProvider;
import net.sevenstars.middleearth.features.ruinworks.datagen.RuinStationProvider;
import net.sevenstars.middleearth.features.ruinworks.datagen.RuinVesselProvider;

import net.fabricmc.fabric.api.datagen.v1.DataGeneratorEntrypoint;
import net.fabricmc.fabric.api.datagen.v1.FabricDataGenerator;
import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.minecraft.registry.RegistryBuilder;
import net.minecraft.registry.RegistryKeys;
import net.sevenstars.middleearth.datageneration.providers.tags.EntityTypeTagProvider;
import net.sevenstars.middleearth.datageneration.providers.dynamic.DeepDamageTypesProvider;
import net.sevenstars.middleearth.datageneration.content.BuildProjectEntries;
import net.sevenstars.middleearth.datageneration.content.HuntYieldEntries;
import net.sevenstars.middleearth.datageneration.providers.CodecFileProvider;
import net.sevenstars.middleearth.features.npcs.routine.HuntYields;
import net.sevenstars.middleearth.features.world.structure.build.BuildProject;
import net.sevenstars.middleearth.datageneration.providers.dynamic.SettlementDataProvider;
import net.sevenstars.middleearth.datageneration.content.MountRiderEntries;
import net.sevenstars.middleearth.features.wildlife.MountRiderList;
import net.sevenstars.middleearth.datageneration.providers.BlockLootTableProvider;
import net.sevenstars.middleearth.common.weather.datagen.ClimateFileProvider;
import net.sevenstars.middleearth.common.weather.datagen.WeatherDataProvider;
import net.sevenstars.middleearth.datageneration.providers.DataWorldGenerator;
import net.sevenstars.middleearth.datageneration.providers.worldgen.FeatureWorldgenBootstraps;
import net.sevenstars.middleearth.datageneration.providers.EnchantmentProvider;
import net.sevenstars.middleearth.datageneration.providers.LanguageProvider;
import net.sevenstars.middleearth.datageneration.providers.models.BlockModelProvider;
import net.sevenstars.middleearth.datageneration.providers.models.ItemModelProvider;
import net.sevenstars.middleearth.datageneration.providers.recipes.*;
import net.sevenstars.middleearth.datageneration.providers.tags.BiomeTagProvider;
import net.sevenstars.middleearth.datageneration.providers.tags.FeatureBiomeTagProvider;
import net.sevenstars.middleearth.datageneration.providers.tags.RingWordTagProvider;
import net.sevenstars.middleearth.datageneration.providers.tags.BlockTagProvider;
import net.sevenstars.middleearth.datageneration.providers.tags.ItemTagProvider;
import net.sevenstars.middleearth.enchantments.EnchantmentsME;
import net.sevenstars.middleearth.item.utils.SmithingTrimMaterialsME;
import net.sevenstars.middleearth.item.utils.SmithingTrimPatternsME;
import net.sevenstars.middleearth.registries.AtlasesME;
import net.sevenstars.middleearth.registries.CharacterMaterialsRegistryME;
import net.sevenstars.middleearth.registries.CharacterPatternsRegistryME;
import net.sevenstars.middleearth.registries.DynamicRegistriesME;
import net.sevenstars.middleearth.features.generation.biomes.caves.CaveBiomesME;
import net.sevenstars.middleearth.features.generation.biomes.surface.BiomesME;
import net.sevenstars.middleearth.features.generation.worldfeatures.boulder.BoulderConfiguredFeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.boulder.BoulderPlacedFeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.chain.ChainConfiguredFeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.misc.MiscConfiguredFeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.misc.MiscPlacedFeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.ores.OreConfiguredFeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.ores.OrePlacedFeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.TreeConfiguredFeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.TreePlacedFeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.MushroomTreeConfiguredFeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.underground.CavesConfiguredFeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.underground.CavesPlacedFeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.vegetation.VegetationConfiguredFeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.vegetation.VegetationPlacedFeatureRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.underground.gems.GemOreFeatureRegistryME;

public class DataGeneration implements DataGeneratorEntrypoint {
    public static boolean isDataGen = false;

    @Override
    public void onInitializeDataGenerator(FabricDataGenerator fabricDataGenerator) {
        isDataGen = true;

        HelpingGenerator.generateFiles();

        var pack = fabricDataGenerator.createPack();
        // the recipe providers record their unlocks; the index is written after them
        RecipeUnlockIndex unlocks = new RecipeUnlockIndex();
        // Atlases
        AtlasesME.addProviders(pack);
        // Custom Dynamic Registries
        DynamicRegistriesME.addProviders(pack);
        // Others
        pack.addProvider((output, registries) -> new InscriptionRecipeProvider(output, registries, unlocks));
        pack.addProvider(BlockTagProvider::new);
        pack.addProvider(BlockLootTableProvider::new);
        ItemTagProvider itemTags = pack.addProvider(ItemTagProvider::new);
        pack.addProvider((output, registries) -> new GoodsSpriteListProvider(output, itemTags.getTagLookupFuture()));
        pack.addProvider(BiomeTagProvider::new);
        pack.addProvider(FeatureBiomeTagProvider::new);
        pack.addProvider(RingWordTagProvider::new);
        pack.addProvider(EntityTypeTagProvider::new);
        pack.addProvider(BlockModelProvider::new);
        pack.addProvider(ItemModelProvider::new);
        pack.addProvider((output, registries) -> new RecipeProvider(output, registries, unlocks));
        pack.addProvider((output, registries) -> new LapidaryRecipeProvider(output, registries, unlocks));
        pack.addProvider((output, registries) -> new ArtisanTableHandheldRecipeProvider(output, registries, unlocks));
        pack.addProvider((output, registries) -> new ArtisanTableArmorRecipeProvider(output, registries, unlocks));
        pack.addProvider((output, registries) -> new ArtisanTableGenericArmorRecipeProvider(output, registries, unlocks));
        pack.addProvider(unlocks::provider);
        pack.addProvider(DataWorldGenerator::new);
        ClimateFileProvider.addProviders(pack);
        pack.addProvider(WeatherDataProvider::new);
        pack.addProvider(LanguageProvider::new);
        pack.addProvider(EnchantmentProvider::new);
        pack.addProvider(SettlementDataProvider::new);
        // read by reload listeners, written through the codecs they read with
        pack.addProvider((FabricDataOutput output) -> new CodecFileProvider<>(output, "hunt_yields", HuntYields.Entry.CODEC, HuntYieldEntries::entries));
        pack.addProvider((FabricDataOutput output) -> new CodecFileProvider<>(output, "build_project", BuildProject.CODEC, BuildProjectEntries::entries));
        pack.addProvider((FabricDataOutput output) -> new CodecFileProvider<>(output, "mount_riders", MountRiderList.CODEC, MountRiderEntries::entries));
        pack.addProvider(DeepDamageTypesProvider::new);
        // structure, ruin, remains, dig and creature loot; structure biome tags; ruin repairs
        StructureLootProvider.addTo(pack);
        pack.addProvider(StructureBiomeTagProvider::new);
        pack.addProvider(RuinStationProvider::new);
        pack.addProvider(RuinVesselProvider::new);
        pack.addProvider(AdvancementProvider::new);
        pack.addProvider(TongsHoldsProvider::new);
        pack.addProvider(TrimMaterialProvider::new);
    }

    @Override
    public void buildRegistry(RegistryBuilder registryBuilder) {
        DataGeneratorEntrypoint.super.buildRegistry(registryBuilder);
        registryBuilder.addRegistry(RegistryKeys.BIOME, BiomesME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.BIOME, CaveBiomesME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.CONFIGURED_FEATURE, TreeConfiguredFeatureRegistryME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.CONFIGURED_FEATURE, VegetationConfiguredFeatureRegistryME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.CONFIGURED_FEATURE, BoulderConfiguredFeatureRegistryME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.CONFIGURED_FEATURE, OreConfiguredFeatureRegistryME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.CONFIGURED_FEATURE, CavesConfiguredFeatureRegistryME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.CONFIGURED_FEATURE, MiscConfiguredFeatureRegistryME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.CONFIGURED_FEATURE, MushroomTreeConfiguredFeatureRegistryME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.CONFIGURED_FEATURE, ChainConfiguredFeatureRegistryME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.PLACED_FEATURE, TreePlacedFeatureRegistryME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.PLACED_FEATURE, VegetationPlacedFeatureRegistryME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.PLACED_FEATURE, BoulderPlacedFeatureRegistryME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.PLACED_FEATURE, OrePlacedFeatureRegistryME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.PLACED_FEATURE, CavesPlacedFeatureRegistryME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.PLACED_FEATURE, MiscPlacedFeatureRegistryME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.CONFIGURED_FEATURE, GemOreFeatureRegistryME::bootstrapConfigured);
        registryBuilder.addRegistry(RegistryKeys.PLACED_FEATURE, GemOreFeatureRegistryME::bootstrapPlaced);
        registryBuilder.addRegistry(RegistryKeys.CONFIGURED_FEATURE, FeatureWorldgenBootstraps::configured);
        registryBuilder.addRegistry(RegistryKeys.PLACED_FEATURE, FeatureWorldgenBootstraps::placed);

        registryBuilder.addRegistry(DynamicRegistriesME.SKIN_MATERIAL, CharacterMaterialsRegistryME::bootstrapSkins);
        registryBuilder.addRegistry(DynamicRegistriesME.SKIN_PATTERN, CharacterPatternsRegistryME::bootstrapSkins);

        registryBuilder.addRegistry(DynamicRegistriesME.HAIR_MATERIAL, CharacterMaterialsRegistryME::bootstrapHairs);
        registryBuilder.addRegistry(DynamicRegistriesME.HAIR_PATTERN, CharacterPatternsRegistryME::bootstrapHairs);

        registryBuilder.addRegistry(DynamicRegistriesME.EYE_MATERIAL, CharacterMaterialsRegistryME::bootstrapEyes);
        registryBuilder.addRegistry(DynamicRegistriesME.EYE_PATTERN, CharacterPatternsRegistryME::bootstrapEyes);

        // Mod Dynamic
        DynamicRegistriesME.prepareBoostrap(registryBuilder);
        SettlementDataProvider.bootstrap(registryBuilder);

        // Vanilla registries
        registryBuilder.addRegistry(RegistryKeys.TRIM_MATERIAL, SmithingTrimMaterialsME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.TRIM_PATTERN, SmithingTrimPatternsME::bootstrap);
        registryBuilder.addRegistry(RegistryKeys.ENCHANTMENT, EnchantmentsME::bootstrap);
    }
}
