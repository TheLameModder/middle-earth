package net.sevenstars.middleearth.common.weather.datagen;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.minecraft.data.DataOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.DataWriter;
import net.minecraft.registry.RegistryKey;
import net.minecraft.util.Identifier;
import net.minecraft.world.biome.Biome;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.common.weather.BiomeFogData;
import net.sevenstars.middleearth.common.weather.SkyData;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;

/**
 * Datagen: the sky and fog files the weather reloaders read. Both formats are read key by key, and a key that is
 * left out means something (the profile default, or no rule of that kind), so each entry writes only what it sets.
 */
public class WeatherDataProvider implements DataProvider {
    private final DataOutput.PathResolver skies;
    private final DataOutput.PathResolver fogs;

    public WeatherDataProvider(FabricDataOutput output) {
        this.skies = output.getResolver(DataOutput.OutputType.DATA_PACK, SkyData.FOLDER);
        this.fogs = output.getResolver(DataOutput.OutputType.DATA_PACK, BiomeFogData.FOLDER);
    }

    @Override
    public CompletableFuture<?> run(DataWriter writer) {
        List<CompletableFuture<?>> writes = new ArrayList<>();
        for (Entry sky : SkyContent.entries()) writes.add(write(writer, skies, sky));
        for (Entry fog : FogContent.entries()) writes.add(write(writer, fogs, fog));
        return CompletableFuture.allOf(writes.toArray(CompletableFuture[]::new));
    }

    private static CompletableFuture<?> write(DataWriter writer, DataOutput.PathResolver folder, Entry entry) {
        return DataProvider.writeToPath(writer, entry.json, folder.resolveJson(Identifier.of(MiddleEarth.MOD_ID, entry.name)));
    }

    @Override
    public String getName() {
        return "Sky and fog";
    }

    /** One file: its name and the keys it sets, in the order they were set. */
    static class Entry {
        private final String name;
        private final JsonObject json = new JsonObject();

        Entry(String name, List<RegistryKey<Biome>> biomes) {
            this.name = name;
            if (biomes.isEmpty()) return;
            JsonArray list = new JsonArray();
            for (RegistryKey<Biome> biome : biomes) list.add(biome.getValue().toString());
            json.add("biomes", list);
        }

        void put(String key, float value) {
            json.addProperty(key, value);
        }

        void put(String key, int value) {
            json.addProperty(key, value);
        }

        void put(String key, boolean value) {
            json.addProperty(key, value);
        }

        void put(String key, float... values) {
            JsonArray list = new JsonArray();
            for (float value : values) list.add(value);
            json.add(key, list);
        }
    }
}