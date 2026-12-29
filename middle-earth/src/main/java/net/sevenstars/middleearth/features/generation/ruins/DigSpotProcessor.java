package net.sevenstars.middleearth.features.generation.ruins;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.structure.StructurePlacementData;
import net.minecraft.structure.StructureTemplate.StructureBlockInfo;
import net.minecraft.structure.processor.StructureProcessor;
import net.minecraft.structure.processor.StructureProcessorType;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.ServerWorldAccess;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.special.ruintraps.RuinTrapBlocks;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

// Strews a template with the leavings of the people who lived there: some open floors of gravel, sand, dirt, mud or
// silt become dig spots that roll the site's finds table. Each spot is picked and seeded from the world seed and its
// position, so every copy of a template is strewn differently. No spot is made over a trap or within a block of a
// jigsaw doorway
public final class DigSpotProcessor extends StructureProcessor {
    public static final MapCodec<DigSpotProcessor> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("site").forGetter(p -> p.site),
            Codec.floatRange(0, 1).optionalFieldOf("dig_chance", 0.04f).forGetter(p -> p.digChance)
    ).apply(i, DigSpotProcessor::new));
    public static final StructureProcessorType<DigSpotProcessor> TYPE = () -> CODEC;

    // spreads neighbouring positions across the seed space before they seed a spot's random
    private static final long POSITION_MIX = 0x9E3779B97F4A7C15L;
    private static final long SALT = 0x5DEECE66DL;

    private final String site;
    private final float digChance;

    public DigSpotProcessor(String site, float digChance) {
        this.site = site;
        this.digChance = digChance;
    }

    public static void register() {
        Registry.register(Registries.STRUCTURE_PROCESSOR, MiddleEarth.id("dig_spots"), TYPE);
    }

    @Override
    public List<StructureBlockInfo> reprocess(ServerWorldAccess world, BlockPos pos, BlockPos pivot, List<StructureBlockInfo> originals,
                                              List<StructureBlockInfo> currents, StructurePlacementData data) {
        Map<BlockPos, StructureBlockInfo> at = new HashMap<>(currents.size() * 2);
        Set<BlockPos> kept = new HashSet<>();
        for (StructureBlockInfo info : currents) {
            at.put(info.pos(), info);
            if (info.state().isOf(Blocks.JIGSAW)) {
                for (BlockPos near : BlockPos.iterate(info.pos().add(-1, -1, -1), info.pos().add(1, 1, 1))) kept.add(near.toImmutable());
            }
        }
        long worldSeed = world.toServerWorld().getSeed();
        List<StructureBlockInfo> out = new ArrayList<>(currents.size());
        for (StructureBlockInfo info : currents) {
            out.add(kept.contains(info.pos()) || trap(info) ? info : strew(info, at, worldSeed));
        }
        return out;
    }

    private StructureBlockInfo strew(StructureBlockInfo info, Map<BlockPos, StructureBlockInfo> at, long worldSeed) {
        BlockPos p = info.pos();
        Random random = Random.create(worldSeed ^ p.asLong() * POSITION_MIX ^ SALT);
        Block buried = RuinRemnants.buried(info.state());
        if (buried == null || !open(at.get(p.up()))) return info;
        StructureBlockInfo under = at.get(p.down());
        if (under != null && trap(under)) return info;
        if (random.nextFloat() >= digChance) return info;
        return withTable(p, buried.getDefaultState(), RuinRemnants.groundTable(site).getValue().toString(), random.nextLong());
    }

    private static boolean trap(StructureBlockInfo info) {
        BlockState state = info.state();
        return state.isOf(RuinTrapBlocks.LOOSE_FLAGSTONE) || state.isOf(RuinTrapBlocks.ROTTEN_FLOOR) || state.isOf(RuinTrapBlocks.CRACKED_CEILING)
                || state.isOf(RuinTrapBlocks.WATER_CURRENT) || state.isOf(RuinTrapBlocks.DART_SLIT) || state.isOf(RuinTrapBlocks.SLUICE_GRATE);
    }

    private static boolean open(StructureBlockInfo info) {
        return info != null && info.state().isAir();
    }

    private static StructureBlockInfo withTable(BlockPos pos, BlockState state, String table, long seed) {
        NbtCompound nbt = new NbtCompound();
        nbt.putString("LootTable", table);
        nbt.putLong("LootTableSeed", seed);
        return new StructureBlockInfo(pos, state, nbt);
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return TYPE;
    }
}
