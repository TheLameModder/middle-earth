package net.sevenstars.middleearth.features.generation.worldfeatures.tree.trunks;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.TestableWorld;
import net.minecraft.world.gen.feature.TreeFeature;
import net.minecraft.world.gen.feature.TreeFeatureConfig;
import net.minecraft.world.gen.foliage.FoliagePlacer;
import net.minecraft.world.gen.trunk.TrunkPlacer;
import net.minecraft.world.gen.trunk.TrunkPlacerType;
import net.sevenstars.middleearth.features.building.sets.BlockRecordTypes;
import net.sevenstars.middleearth.features.generation.gen.TreeGenerationME;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.parts.BranchBlock;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.parts.TreeParts;

import java.util.List;
import java.util.function.BiConsumer;

/**
 * A straight upright trunk of the wood set's rods instead of logs: the bough (8 px) for the lower part, the branch (4 px)
 * above, each joined to the next. The rods are tree parts, so they hold leaves and drop logs like any generated trunk.
 * The wood set comes from the trunk provider's log; a set without rods falls back to that log.
 */
public class RodTrunkPlacer extends TrunkPlacer {
    public static final MapCodec<RodTrunkPlacer> CODEC = RecordCodecBuilder.mapCodec(instance ->
            fillTrunkPlacerFields(instance)
                    .and(Codec.floatRange(0f, 1f).fieldOf("bough_share").forGetter(p -> p.boughShare))
                    .apply(instance, RodTrunkPlacer::new));

    protected final float boughShare; // share of the trunk, from the foot, made of bough

    public RodTrunkPlacer(int baseHeight, int firstRandomHeight, int secondRandomHeight, float boughShare) {
        super(baseHeight, firstRandomHeight, secondRandomHeight);
        this.boughShare = boughShare;
    }

    @Override
    protected TrunkPlacerType<?> getType() {
        return TreeGenerationME.ROD_TRUNK_PLACER;
    }

    @Override
    public List<FoliagePlacer.TreeNode> generate(TestableWorld world, BiConsumer<BlockPos, BlockState> replacer, Random random,
                                                 int height, BlockPos startPos, TreeFeatureConfig config) {
        setToDirt(world, replacer, random, startPos.down(), config);
        BlockState log = config.trunkProvider.get(random, startPos);
        BlockRecordTypes.WoodSet set = TreeParts.setForLog(log.getBlock());
        int boughs = Math.round(height * boughShare);
        BlockPos.Mutable pos = new BlockPos.Mutable();
        for (int y = 0; y < height; y++) {
            pos.set(startPos, 0, y, 0);
            if (!TreeFeature.canReplace(world, pos)) continue;
            Block rod = set == null ? null : y < boughs ? set.bough() : set.branch();
            replacer.accept(pos.toImmutable(), rod == null ? log : upright(rod));
        }
        return List.of(new FoliagePlacer.TreeNode(startPos.up(height), 0, false));
    }

    // arms up and down: the foot stands on the ground and the top reaches into the leaf column above it
    private static BlockState upright(Block rod) {
        return rod.getDefaultState().with(BranchBlock.DOWN, true).with(BranchBlock.UP, true).with(TreeParts.TREE_PART, true);
    }
}
