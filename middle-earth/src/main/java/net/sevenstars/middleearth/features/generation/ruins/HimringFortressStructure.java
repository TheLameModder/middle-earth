package net.sevenstars.middleearth.features.generation.ruins;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructurePiecesCollector;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.gen.structure.Structure;
import net.minecraft.world.gen.structure.StructureType;
import net.sevenstars.middleearth.features.generation.placement.SitedSpread;

import java.util.List;
import java.util.Optional;

// The fortress on the crown of Himring. Its structure set (sited_spread) names the site and starts it there alone; the
// JSON's "ground" sets the mound it stands on (MoundGround) and its "layout" the rules its templates are laid by
// (HimringLayout). The court floor is set so even the outer courtyard stands above every rise out to the outer wall;
// the ground piece raises the hill to it, then HimringAssembler lays the jigsaw templates
public final class HimringFortressStructure extends Structure {
    public static final MapCodec<HimringFortressStructure> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            configCodecBuilder(i),
            MoundGround.CODEC.optionalFieldOf("ground", MoundGround.HIMRING).forGetter(s -> s.ground),
            HimringLayout.CODEC.optionalFieldOf("layout", HimringLayout.HIMRING).forGetter(s -> s.layout)
    ).apply(i, HimringFortressStructure::new));

    private final MoundGround ground;
    private final HimringLayout layout;

    public HimringFortressStructure(Config config, MoundGround ground, HimringLayout layout) {
        super(config);
        this.ground = ground;
        this.layout = layout;
    }

    @Override
    protected Optional<StructurePosition> getStructurePosition(Context context) {
        ChunkPos chunk = context.chunkPos();
        BlockPos site = SitedSpread.site(context, this).orElse(chunk.getCenterAtY(0));
        if (!chunk.equals(new ChunkPos(site))) return Optional.empty();
        int floor = ground.floorAt(site.getX(), site.getZ());
        BlockPos center = site.withY(floor);
        Random random = Random.create(context.seed() ^ center.asLong());
        BlockRotation rotation = BlockRotation.random(random);
        List<StructurePiece> pieces = HimringAssembler.assemble(context, random, center, rotation, layout, ground);
        if (pieces.isEmpty()) return Optional.empty();
        StructurePiecesCollector collector = new StructurePiecesCollector();
        collector.addPiece(new HimringFortressPiece(center, floor, rotation, ground.run(site.getX(), site.getZ(), floor), ground));
        pieces.forEach(collector::addPiece);
        return Optional.of(new StructurePosition(center, Either.right(collector)));
    }

    @Override
    public StructureType<?> getType() {
        return Ruins.HIMRING_FORTRESS;
    }
}
