package net.sevenstars.middleearth.features.generation.worldfeatures.tree;

import com.mojang.serialization.MapCodec;
import net.minecraft.block.BlockState;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.gen.feature.FeaturePlacementContext;
import net.minecraft.world.gen.placementmodifier.PlacementModifier;
import net.minecraft.world.gen.placementmodifier.PlacementModifierType;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.parts.TreeParts;

import java.util.stream.Stream;

/**
 * Drops a spot through tree wood, leaves and open air to the ground under them, so a tree in a group can stand
 * beneath a neighbour's low branches instead of being set on them. A spot over water stays on the water, and one
 * still over tree after MAX_DROP blocks is given up.
 */
public final class GroundUnderCrownPlacementModifier extends PlacementModifier {
    private static final GroundUnderCrownPlacementModifier INSTANCE = new GroundUnderCrownPlacementModifier();
    public static final MapCodec<GroundUnderCrownPlacementModifier> CODEC = MapCodec.unit(() -> INSTANCE);
    public static final PlacementModifierType<GroundUnderCrownPlacementModifier> TYPE = () -> CODEC;
    // deeper than any tree a group places is tall
    private static final int MAX_DROP = 24;

    private GroundUnderCrownPlacementModifier() {
    }

    public static GroundUnderCrownPlacementModifier of() {
        return INSTANCE;
    }

    @Override
    public Stream<BlockPos> getPositions(FeaturePlacementContext context, Random random, BlockPos pos) {
        BlockPos.Mutable at = pos.mutableCopy(), below = new BlockPos.Mutable();
        for (int i = 0; i < MAX_DROP && at.getY() > context.getBottomY(); i++) {
            BlockState ground = context.getBlockState(below.set(at.getX(), at.getY() - 1, at.getZ()));
            if (!passesThrough(ground)) return Stream.of(at.toImmutable());
            at.setY(at.getY() - 1);
        }
        return Stream.empty();
    }

    private static boolean passesThrough(BlockState state) {
        if (!state.getFluidState().isEmpty()) return false;
        return state.isAir() || state.isReplaceable() || state.isIn(BlockTags.LEAVES) || TreeParts.isTreeWood(state);
    }

    @Override
    public PlacementModifierType<?> getType() {
        return TYPE;
    }
}
