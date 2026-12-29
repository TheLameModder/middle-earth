package net.sevenstars.middleearth.perf;

import com.mojang.serialization.Codec;
import net.minecraft.block.BlockState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.util.collection.PackedIntegerArray;
import net.minecraft.util.collection.PaletteStorage;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.BiMapPalette;
import net.minecraft.world.chunk.Palette;
import net.minecraft.world.chunk.PaletteProvider;
import net.minecraft.world.chunk.PaletteResizeListener;
import net.minecraft.world.chunk.PalettedContainer;
import net.minecraft.world.chunk.PalettesFactory;
import net.minecraft.world.chunk.ReadableContainer;
import net.sevenstars.middleearth.mixin.perf.PalettedContainerDataAccessor;

import java.util.List;
import java.util.Optional;
import java.util.stream.LongStream;

/**
 * A chunk section's block-state and biome containers written straight to NBT on save, without the record codec's
 * builders and results. The result is the compound the codec builds: "palette" (each entry as its element codec writes
 * it: a block state's compound, from StateNbtCache; a biome's id) and, for more than one entry, "data" as a long
 * array. A paletted container is packed here the way its own serialize packs it (the used entries in first-seen order,
 * the provider's bits for that many), but into the one long array the NBT keeps; serialize's int array, stream and
 * second copy are left out. Other containers go through their serialize, and anything else returns null, so the save
 * goes through the codec as before.
 */
public final class SectionNbt {
    private static final String PALETTE = "palette";
    private static final String DATA = "data";
    // palette indices of one container, by saving thread: a section's 4096 blocks and its 64 biome cells
    private static final ThreadLocal<int[][]> INDICES = ThreadLocal.withInitial(() -> new int[][]{new int[4096], new int[64]});

    private SectionNbt() {
    }

    @SuppressWarnings("unchecked")
    public static NbtElement encode(PalettesFactory factory, Codec<?> codec, Object value) {
        if (!(value instanceof ReadableContainer<?> container)) return null;
        if (codec == factory.blockStatesContainerCodec())
            return container((ReadableContainer<BlockState>) container, factory.blockStatesStrategy(), true);
        if (codec == factory.biomeContainerCodec())
            return container((ReadableContainer<RegistryEntry<Biome>>) container, factory.biomeStrategy(), false);
        return null;
    }

    private static <T> NbtCompound container(ReadableContainer<T> container, PaletteProvider<T> provider, boolean states) {
        if (container instanceof PalettedContainer<T> paletted && paletted instanceof PalettedContainerDataAccessor)
            return packed(paletted, provider, states);
        ReadableContainer.Serialized<T> serialized = container.serialize(provider);
        Optional<LongStream> data = serialized.storage();
        return compound(serialized.paletteEntries(), data.isPresent() ? data.get().toArray() : null, states);
    }

    // PalettedContainer.serialize, with its repack, writing into one long array. Called from SerializedChunk.serialize on
    // the chunk saver threads, on the section copies the server thread made for the save, so the lock never contends:
    // it is vanilla's misuse detector, kept so a live container written to mid-save still fails loudly
    @SuppressWarnings("unchecked")
    private static <T> NbtCompound packed(PalettedContainer<T> container, PaletteProvider<T> provider, boolean states) {
        container.lock();
        try {
            PalettedContainer.Data<T> data = (PalettedContainer.Data<T>) ((PalettedContainerDataAccessor) container).middleearth$data();
            PaletteStorage storage = data.storage();
            Palette<T> from = data.palette();
            BiMapPalette<T> used = new BiMapPalette<>(storage.getElementBits());
            int size = storage.getSize();
            int[] indices = indices(size);
            storage.writePaletteIndices(indices);
            PaletteResizeListener<T> noResize = PaletteResizeListener.throwing();
            int last = -1, mapped = -1;
            for (int i = 0; i < size; i++) {
                int index = indices[i];
                if (index != last) {
                    last = index;
                    mapped = used.index(from.get(index), noResize);
                }
                indices[i] = mapped;
            }
            int bits = provider.createTypeFromSize(used.getSize()).bitsInStorage();
            long[] longs = bits == 0 ? null : new PackedIntegerArray(bits, provider.getSize(), indices).getData();
            return compound(used.getElements(), longs, states);
        } finally {
            container.unlock();
        }
    }

    private static int[] indices(int size) {
        for (int[] scratch : INDICES.get()) if (scratch.length == size) return scratch;
        return new int[size];
    }

    private static <T> NbtCompound compound(List<T> entries, long[] data, boolean states) {
        NbtList palette = new NbtList();
        for (int i = 0, n = entries.size(); i < n; i++) {
            NbtElement entry = states ? StateNbtCache.nbt((BlockState) entries.get(i)) : biome((RegistryEntry<?>) entries.get(i));
            if (entry == null) return null;
            palette.add(entry);
        }
        NbtCompound out = new NbtCompound();
        out.put(PALETTE, palette);
        if (data != null) out.putLongArray(DATA, data);
        return out;
    }

    private static NbtElement biome(RegistryEntry<?> entry) {
        Optional<? extends RegistryKey<?>> key = entry.getKey();
        return key.isPresent() ? NbtString.of(key.get().getValue().toString()) : null;
    }
}
