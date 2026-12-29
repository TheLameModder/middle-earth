package net.sevenstars.middleearth.test;

import com.mojang.serialization.Codec;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.ChunkSection;
import net.minecraft.world.chunk.PalettedContainer;
import net.minecraft.world.chunk.PalettesFactory;
import net.minecraft.world.chunk.WorldChunk;
import net.sevenstars.middleearth.perf.SectionNbt;
import net.sevenstars.middleearth.perf.StateNbtCache;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;

/**
 * Saved sections must stay byte for byte what the vanilla codecs write: every block state's cached NBT, and section
 * containers packed by SectionNbt, across every palette size that changes the bits per entry.
 */
public class SectionNbtTests {
    private static final int[] STATE_PALETTE_SIZES = {1, 2, 3, 15, 16, 17, 255, 256, 257, 300};
    private static final int MAX_BIOME_PALETTE = 64;
    private static final int SECTION_BLOCKS = 4096, SECTION_SIDE = 16, BIOME_SIDE = 4;
    private static final long SEED = 0x5EC7_10A1L;

    @GameTest
    public void everyStateEncodesAsTheCodecDoes(TestContext context) {
        int states = 0;
        for (BlockState state : Block.STATE_IDS) {
            NbtElement codec = BlockState.CODEC.encodeStart(NbtOps.INSTANCE, state).result().orElse(null);
            NbtElement cached = StateNbtCache.nbt(state);
            context.assertTrue(codec != null && codec.equals(cached), "cached NBT differs from the codec's for " + state);
            context.assertTrue(Arrays.equals(bytes(codec), bytes(StateNbtCache.nbt(state))), "cached NBT bytes differ for " + state);
            states++;
        }
        // a copy handed out can be changed without touching the cache
        BlockState any = Block.STATE_IDS.get(1);
        NbtCompound first = (NbtCompound) StateNbtCache.nbt(any);
        first.putString("middleearth_test", "changed");
        context.assertFalse(((NbtCompound) StateNbtCache.nbt(any)).contains("middleearth_test"), "a changed copy reached the cache");
        context.assertTrue(states > 1000, "only " + states + " block states checked");
        context.complete();
    }

    @GameTest
    public void sectionsEncodeAsTheCodecDoes(TestContext context) {
        ServerWorld world = context.getWorld();
        PalettesFactory factory = world.getPalettesFactory();
        Random random = new Random(SEED);
        List<BlockState> all = new ArrayList<>();
        for (BlockState state : Block.STATE_IDS) all.add(state);
        for (int size : STATE_PALETTE_SIZES) {
            PalettedContainer<BlockState> container = factory.getBlockStateContainer();
            fill(container, all.subList(0, size), SECTION_SIDE, random);
            same(context, factory, factory.blockStatesContainerCodec(), container, size + " block states");
        }
        List<RegistryEntry<Biome>> biomes = new ArrayList<>();
        world.getRegistryManager().getOrThrow(RegistryKeys.BIOME).streamEntries().limit(MAX_BIOME_PALETTE).forEach(biomes::add);
        for (int size = 1; size <= biomes.size(); size++) {
            PalettedContainer<RegistryEntry<Biome>> container = factory.getBiomeContainer();
            fill(container, biomes.subList(0, size), BIOME_SIDE, random);
            same(context, factory, factory.biomeContainerCodec(), container, size + " biomes");
        }
        // generated sections around the test, as they are saved
        ChunkPos centre = new ChunkPos(context.getAbsolutePos(BlockPos.ORIGIN));
        int sections = 0;
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                WorldChunk chunk = world.getChunk(centre.x + dx, centre.z + dz);
                for (ChunkSection section : chunk.getSectionArray()) {
                    same(context, factory, factory.blockStatesContainerCodec(), section.getBlockStateContainer(), "a generated section");
                    same(context, factory, factory.biomeContainerCodec(), section.getBiomeContainer(), "a generated section's biomes");
                    sections++;
                }
            }
        context.assertTrue(sections > 0, "no generated sections checked");
        context.complete();
    }

    // every entry used once, in order, then the rest of the container drawn from them
    private static <T> void fill(PalettedContainer<T> container, List<T> entries, int side, Random random) {
        int cells = side * side * side;
        for (int i = 0; i < cells; i++) {
            T value = i < entries.size() ? entries.get(i) : entries.get(random.nextInt(entries.size()));
            container.set(i % side, i / (side * side), (i / side) % side, value);
        }
    }

    @SuppressWarnings("unchecked")
    private static <C> void same(TestContext context, PalettesFactory factory, Codec<C> codec, Object container, String what) {
        NbtElement vanilla = codec.encodeStart(NbtOps.INSTANCE, (C) container).result().orElse(null);
        NbtElement direct = SectionNbt.encode(factory, codec, container);
        context.assertTrue(direct != null, "SectionNbt fell back to the codec for " + what);
        context.assertTrue(vanilla != null && vanilla.equals(direct), "SectionNbt differs from the codec for " + what);
        context.assertTrue(Arrays.equals(bytes(vanilla), bytes(direct)), "SectionNbt bytes differ from the codec's for " + what);
    }

    private static byte[] bytes(NbtElement nbt) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try (DataOutputStream data = new DataOutputStream(out)) {
            NbtIo.write(nbt, data);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }
}
