package net.sevenstars.middleearth.datageneration.providers;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.minecraft.data.DataOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.DataWriter;
import net.minecraft.util.Identifier;

import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;

/**
 * Writes data read by a plain reload listener rather than a registry: one file per entry under
 * data/<namespace>/<folder>/, encoded with the codec the listener reads it back with.
 */
public class CodecFileProvider<T> implements DataProvider {
    private final DataOutput.PathResolver path;
    private final Codec<T> codec;
    private final Supplier<Map<Identifier, T>> entries;
    private final String folder;

    public CodecFileProvider(FabricDataOutput output, String folder, Codec<T> codec, Supplier<Map<Identifier, T>> entries) {
        this.path = output.getResolver(DataOutput.OutputType.DATA_PACK, folder);
        this.codec = codec;
        this.entries = entries;
        this.folder = folder;
    }

    @Override
    public CompletableFuture<?> run(DataWriter writer) {
        return DataProvider.writeAllToPath(writer, codec, path, entries.get());
    }

    @Override
    public String getName() {
        return "Middle-earth " + folder;
    }
}
