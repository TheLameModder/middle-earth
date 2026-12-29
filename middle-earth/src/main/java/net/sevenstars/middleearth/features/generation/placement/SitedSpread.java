package net.sevenstars.middleearth.features.generation.placement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.math.random.CheckedRandom;
import net.minecraft.util.math.random.ChunkRandom;
import net.minecraft.world.gen.chunk.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.gen.chunk.placement.SpreadType;
import net.minecraft.world.gen.chunk.placement.StructurePlacementCalculator;
import net.minecraft.world.gen.chunk.placement.StructurePlacementType;
import net.minecraft.world.gen.structure.Structure;
import net.sevenstars.middleearth.features.generation.map.MiddleEarthMapConfigs;

import java.util.Optional;

/**
 * Random spread with an authored place, for structure sets. With a site, the one chunk holding it is every region's
 * start chunk, so the map has exactly one start and /locate, which asks each region for its start chunk, finds it from
 * anywhere. With a region box, an ordinary spread whose starts must fall in the box, by the same roll the island ruins
 * have always used, so the start chunks of existing worlds stay where they were. Coordinates are authored on the
 * iteration-3 map and scaled to the running one.
 */
public final class SitedSpread extends RandomSpreadStructurePlacement {
    private static final double MAP_SCALE = Math.pow(2, MiddleEarthMapConfigs.MAP_ITERATION - 3);

    public record Site(int x, int z) {
        static final Codec<Site> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.fieldOf("x").forGetter(Site::x),
                Codec.INT.fieldOf("z").forGetter(Site::z)
        ).apply(i, Site::new));

        public BlockPos pos() {
            return new BlockPos(scaled(x), 0, scaled(z));
        }
    }

    public record Region(int minX, int maxX, int minZ, int maxZ) {
        static final Codec<Region> CODEC = RecordCodecBuilder.<Region>create(i -> i.group(
                Codec.INT.fieldOf("min_x").forGetter(Region::minX),
                Codec.INT.fieldOf("max_x").forGetter(Region::maxX),
                Codec.INT.fieldOf("min_z").forGetter(Region::minZ),
                Codec.INT.fieldOf("max_z").forGetter(Region::maxZ)
        ).apply(i, Region::new)).validate(r -> r.minX <= r.maxX && r.minZ <= r.maxZ ? DataResult.success(r) : DataResult.error(() -> "region min must not exceed max"));

        boolean contains(int x, int z) {
            return x >= scaled(minX) && x <= scaled(maxX) && z >= scaled(minZ) && z <= scaled(maxZ);
        }
    }

    // the spread's own fields, grouped so the whole codec stays within the record builder's arity
    private record Spread(int spacing, int separation, SpreadType spreadType, Optional<Site> site, Optional<Region> region) {
        static final MapCodec<Spread> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.intRange(0, 4096).optionalFieldOf("spacing", 1).forGetter(Spread::spacing),
                Codec.intRange(0, 4096).optionalFieldOf("separation", 0).forGetter(Spread::separation),
                SpreadType.CODEC.optionalFieldOf("spread_type", SpreadType.LINEAR).forGetter(Spread::spreadType),
                Site.CODEC.optionalFieldOf("site").forGetter(Spread::site),
                Region.CODEC.optionalFieldOf("region").forGetter(Spread::region)
        ).apply(i, Spread::new));
    }

    public static final MapCodec<SitedSpread> CODEC = RecordCodecBuilder.<SitedSpread>mapCodec(i -> buildCodec(i)
            .and(Spread.CODEC.forGetter(p -> p.spread))
            .apply(i, SitedSpread::new)).validate(SitedSpread::validate);
    public static final StructurePlacementType<SitedSpread> TYPE = () -> CODEC;

    private final Spread spread;
    private final ChunkPos siteChunk;

    private SitedSpread(Vec3i locateOffset, FrequencyReductionMethod reduction, float frequency, int salt, Optional<ExclusionZone> exclusion, Spread spread) {
        super(locateOffset, reduction, frequency, salt, exclusion, spread.spacing, spread.separation, spread.spreadType);
        this.spread = spread;
        this.siteChunk = spread.site.map(site -> new ChunkPos(site.pos())).orElse(null);
    }

    private static DataResult<SitedSpread> validate(SitedSpread p) {
        Spread s = p.spread;
        if (s.site.isPresent() && s.region.isPresent()) return DataResult.error(() -> "set a site or a region, not both");
        if (s.site.isPresent() && (s.spacing != 1 || s.separation != 0)) return DataResult.error(() -> "a site takes spacing 1 and separation 0");
        if (s.spacing <= s.separation) return DataResult.error(() -> "spacing has to be larger than separation");
        return DataResult.success(p);
    }

    public static int scaled(int authored) {
        return (int) Math.round(authored * MAP_SCALE);
    }

    public Optional<Site> site() {
        return spread.site;
    }

    // the authored site of the set that places this structure, in world blocks (y 0); empty when no set gives it one
    public static Optional<BlockPos> site(Structure.Context context, Structure structure) {
        return context.dynamicRegistryManager().getOrThrow(RegistryKeys.STRUCTURE_SET).stream()
                .filter(set -> set.placement() instanceof SitedSpread sited && sited.siteChunk != null)
                .filter(set -> set.structures().stream().anyMatch(entry -> entry.structure().value() == structure))
                .findFirst()
                .flatMap(set -> ((SitedSpread) set.placement()).site().map(Site::pos));
    }

    @Override
    public ChunkPos getStartChunk(long seed, int regionX, int regionZ) {
        return siteChunk != null ? siteChunk : super.getStartChunk(seed, regionX, regionZ);
    }

    @Override
    protected boolean isStartChunk(StructurePlacementCalculator calculator, int chunkX, int chunkZ) {
        if (!super.isStartChunk(calculator, chunkX, chunkZ)) return false;
        if (spread.region.isEmpty()) return true;
        ChunkRandom random = new ChunkRandom(new CheckedRandom(0L));
        random.setCarverSeed(calculator.getStructureSeed(), chunkX, chunkZ);
        int x = (chunkX << 4) + random.nextInt(16);
        int z = (chunkZ << 4) + random.nextInt(16);
        return spread.region.get().contains(x, z);
    }

    @Override
    public StructurePlacementType<?> getType() {
        return TYPE;
    }
}
