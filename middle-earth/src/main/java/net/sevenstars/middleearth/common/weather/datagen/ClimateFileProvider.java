package net.sevenstars.middleearth.common.weather.datagen;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.datagen.v1.FabricDataGenerator;
import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.fabricmc.fabric.api.datagen.v1.provider.FabricCodecDataProvider;
import net.minecraft.data.DataOutput;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.common.weather.ClimateData;
import net.sevenstars.middleearth.common.weather.WindData;

import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/** Writes one folder of the files ClimateData and WindData read, from ClimateContent. */
public final class ClimateFileProvider<T> extends FabricCodecDataProvider<T> {
    private final String folder;
    private final Consumer<BiConsumer<String, T>> content;

    private ClimateFileProvider(FabricDataOutput output, CompletableFuture<RegistryWrapper.WrapperLookup> registries, String folder, Codec<T> codec,
                                Consumer<BiConsumer<String, T>> content) {
        super(output, registries, DataOutput.OutputType.DATA_PACK, folder, codec);
        this.folder = folder;
        this.content = content;
    }

    public static void addProviders(FabricDataGenerator.Pack pack) {
        pack.addProvider((output, registries) -> new ClimateFileProvider<>(output, registries, ClimateData.FOLDER, ClimateFiles.Climate.CODEC,
                ClimateContent::climate));
        pack.addProvider((output, registries) -> new ClimateFileProvider<>(output, registries, ClimateData.LATITUDE_FOLDER, ClimateFiles.Latitude.CODEC,
                ClimateContent::latitude));
        pack.addProvider((output, registries) -> new ClimateFileProvider<>(output, registries, WindData.WIND_FOLDER, ClimateFiles.Wind.CODEC,
                ClimateContent::wind));
        pack.addProvider((output, registries) -> new ClimateFileProvider<>(output, registries, WindData.PRESSURE_FOLDER, ClimateFiles.Pressure.CODEC,
                ClimateContent::pressure));
    }

    @Override
    protected void configure(BiConsumer<Identifier, T> provider, RegistryWrapper.WrapperLookup lookup) {
        content.accept((name, value) -> provider.accept(MiddleEarth.id(name), value));
    }

    @Override
    public String getName() {
        return "Middle-earth " + folder;
    }
}
