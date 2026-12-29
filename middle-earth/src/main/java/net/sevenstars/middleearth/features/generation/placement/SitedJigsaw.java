package net.sevenstars.middleearth.features.generation.placement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.structure.pool.StructurePoolBasedGenerator;
import net.minecraft.structure.pool.alias.StructurePoolAliasLookup;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.world.gen.HeightContext;
import net.minecraft.world.gen.structure.JigsawStructure;
import net.minecraft.world.gen.structure.Structure;
import net.minecraft.world.gen.structure.StructureType;

import java.util.Optional;

/**
 * A vanilla jigsaw structure with two more settings, for structures that stand on one authored spot: "rotation" fixes
 * the start piece's turn (absent, it is random as in vanilla), and "exact_site" starts it on the site block its
 * SitedSpread set gives, instead of the chunk's corner. Every other field is minecraft:jigsaw's own.
 */
public final class SitedJigsaw extends Structure {
    public static final MapCodec<SitedJigsaw> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            JigsawStructure.CODEC.forGetter(s -> s.jigsaw),
            BlockRotation.CODEC.optionalFieldOf("rotation").forGetter(s -> s.rotation),
            Codec.BOOL.optionalFieldOf("exact_site", false).forGetter(s -> s.exactSite)
    ).apply(i, SitedJigsaw::new));
    public static final StructureType<SitedJigsaw> TYPE = () -> CODEC;

    // read by JigsawStartRotationMixin while this structure's start is laid, on the worldgen thread doing it
    private static final ThreadLocal<BlockRotation> FIXED_ROTATION = new ThreadLocal<>();

    private final JigsawStructure jigsaw;
    private final Optional<BlockRotation> rotation;
    private final boolean exactSite;

    private SitedJigsaw(JigsawStructure jigsaw, Optional<BlockRotation> rotation, boolean exactSite) {
        super(new Config(jigsaw.getValidBiomes(), jigsaw.getStructureSpawns(), jigsaw.getFeatureGenerationStep(), jigsaw.getTerrainAdaptation()));
        this.jigsaw = jigsaw;
        this.rotation = rotation;
        this.exactSite = exactSite;
    }

    public static BlockRotation fixedRotation() {
        return FIXED_ROTATION.get();
    }

    @Override
    protected Optional<StructurePosition> getStructurePosition(Context context) {
        ChunkPos chunk = context.chunkPos();
        int y = jigsaw.startHeight.get(context.random(), new HeightContext(context.chunkGenerator(), context.world()));
        BlockPos start = exactSite
                ? SitedSpread.site(context, this).map(site -> site.withY(y)).orElse(new BlockPos(chunk.getStartX(), y, chunk.getStartZ()))
                : new BlockPos(chunk.getStartX(), y, chunk.getStartZ());
        StructurePoolAliasLookup aliases = StructurePoolAliasLookup.create(jigsaw.poolAliasBindings, start, context.seed());
        rotation.ifPresent(FIXED_ROTATION::set);
        try {
            return StructurePoolBasedGenerator.generate(context, jigsaw.startPool, jigsaw.startJigsawName, jigsaw.size, start, jigsaw.useExpansionHack,
                    jigsaw.projectStartToHeightmap, jigsaw.maxDistanceFromCenter, aliases, jigsaw.dimensionPadding, jigsaw.liquidSettings);
        } finally {
            FIXED_ROTATION.remove();
        }
    }

    @Override
    public StructureType<?> getType() {
        return TYPE;
    }
}
