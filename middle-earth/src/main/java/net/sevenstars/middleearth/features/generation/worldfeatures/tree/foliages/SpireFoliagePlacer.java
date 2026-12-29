package net.sevenstars.middleearth.features.generation.worldfeatures.tree.foliages;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.intprovider.IntProvider;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.TestableWorld;
import net.minecraft.world.gen.feature.TreeFeatureConfig;
import net.minecraft.world.gen.foliage.FoliagePlacer;
import net.minecraft.world.gen.foliage.FoliagePlacerType;
import net.sevenstars.middleearth.features.generation.gen.TreeGenerationME;

/**
 * A closed spire of leaves wrapped round a straight trunk, never more than one block out from it, as in the Mediterranean
 * cypress. From a short bare foot up to the top log every layer holds the four sides of the trunk and some of its corners,
 * so no bark shows through. Above the trunk a column of leaves carries on, its sides thinning out raggedly layer by layer,
 * and ends in a single-leaf point.
 */
public class SpireFoliagePlacer extends FoliagePlacer {
    public static final MapCodec<SpireFoliagePlacer> CODEC = RecordCodecBuilder.mapCodec(instance ->
            fillFoliagePlacerFields(instance)
                    .and(Codec.intRange(0, 4).fieldOf("bare_foot").forGetter(p -> p.bareFoot))
                    .and(Codec.intRange(0, 4).fieldOf("taper").forGetter(p -> p.taper))
                    .and(Codec.intRange(0, 4).fieldOf("tip").forGetter(p -> p.tip))
                    .and(Codec.floatRange(0f, 1f).fieldOf("corner_chance").forGetter(p -> p.cornerChance))
                    .apply(instance, SpireFoliagePlacer::new));

    private static final int[][] SIDES = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
    private static final int[][] CORNERS = {{1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    protected final int bareFoot;   // trunk blocks left bare at the foot
    protected final int taper;      // layers above the top log whose sides thin out toward the top
    protected final int tip;        // single leaves stacked on the taper for the point
    protected final float cornerChance;

    public SpireFoliagePlacer(IntProvider radius, IntProvider offset, int bareFoot, int taper, int tip, float cornerChance) {
        super(radius, offset);
        this.bareFoot = bareFoot;
        this.taper = taper;
        this.tip = tip;
        this.cornerChance = cornerChance;
    }

    @Override
    protected FoliagePlacerType<?> getType() {
        return TreeGenerationME.SPIRE_FOLIAGE;
    }

    // the node sits just above the top log, so the trunk runs from foliageHeight below it up to one below it
    @Override
    protected void generate(TestableWorld world, BlockPlacer placer, Random random, TreeFeatureConfig config, int trunkHeight,
                            TreeNode treeNode, int foliageHeight, int radius, int offset) {
        BlockPos top = treeNode.getCenter();
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int dy = -foliageHeight; dy < 0; dy++) {
            BlockPos layer = top.up(dy);
            for (int[] side : SIDES) placeFoliageBlock(world, placer, random, config, pos.set(layer, side[0], 0, side[1]));
            for (int[] corner : CORNERS) {
                if (random.nextFloat() < cornerChance) placeFoliageBlock(world, placer, random, config, pos.set(layer, corner[0], 0, corner[1]));
            }
        }
        // the leaf column above the trunk holds each side; a side survives less often the higher its layer
        for (int dy = 0; dy < taper; dy++) {
            BlockPos layer = top.up(dy);
            placeFoliageBlock(world, placer, random, config, pos.set(layer));
            float sideChance = (taper - dy) / (taper + 1f);
            for (int[] side : SIDES) {
                if (random.nextFloat() < sideChance) placeFoliageBlock(world, placer, random, config, pos.set(layer, side[0], 0, side[1]));
            }
        }
        for (int dy = taper; dy < taper + tip; dy++) placeFoliageBlock(world, placer, random, config, pos.set(top, 0, dy, 0));
    }

    @Override
    public int getRandomHeight(Random random, int trunkHeight, TreeFeatureConfig config) {
        return Math.max(1, trunkHeight - bareFoot);
    }

    @Override
    protected boolean isInvalidForLeaves(Random random, int dx, int y, int dz, int radius, boolean giantTrunk) {
        return false;
    }
}
