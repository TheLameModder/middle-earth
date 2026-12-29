package net.sevenstars.middleearth.perf;

import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.gen.feature.ConfiguredFeature;
import net.minecraft.world.gen.feature.FeaturePlacementContext;
import net.minecraft.world.gen.feature.PlacedFeature;
import net.minecraft.world.gen.feature.util.FeatureDebugLogger;
import net.minecraft.world.gen.placementmodifier.AbstractConditionalPlacementModifier;
import net.minecraft.world.gen.placementmodifier.CountPlacementModifier;
import net.minecraft.world.gen.placementmodifier.HeightRangePlacementModifier;
import net.minecraft.world.gen.placementmodifier.HeightmapPlacementModifier;
import net.minecraft.world.gen.placementmodifier.NoiseBasedCountPlacementModifier;
import net.minecraft.world.gen.placementmodifier.NoiseThresholdCountPlacementModifier;
import net.minecraft.world.gen.placementmodifier.PlacementModifier;
import net.minecraft.world.gen.placementmodifier.RandomOffsetPlacementModifier;
import net.minecraft.world.gen.placementmodifier.SquarePlacementModifier;
import net.sevenstars.middleearth.mixin.perf.ConditionalModifierInvoker;
import net.sevenstars.middleearth.mixin.perf.CountModifierInvoker;
import net.sevenstars.middleearth.mixin.perf.HeightRangeModifierAccessor;
import net.sevenstars.middleearth.mixin.perf.HeightmapModifierAccessor;
import net.sevenstars.middleearth.mixin.perf.RandomOffsetModifierAccessor;

import java.util.List;
import java.util.stream.Stream;

/**
 * Places a feature the way PlacedFeature does, without its stream pipeline. Vanilla chains one flatMap per placement
 * modifier and pushes each position through the rest of the chain before the next is made, so a modifier's random
 * draws interleave with the feature's own. This walks the chain depth-first in that same order. The common
 * modifiers are computed here with vanilla's draws in vanilla's order; any other modifier, a mod's included, runs
 * through its own getPositions stream at its place in the chain.
 */
public final class PlacementWalk {
    private PlacementWalk() {
    }

    /** What runs at the end of the chain; the feature itself, or a recorder in the tests. */
    public interface Leaf {
        boolean place(FeaturePlacementContext context, Random random, BlockPos pos, ConfiguredFeature<?, ?> feature);
    }

    /** Vanilla's last step: generate, and count it for the feature debug log as vanilla does. */
    public static final Leaf FEATURE = (context, random, pos, feature) -> {
        if (!feature.generate(context.getWorld(), context.getChunkGenerator(), random, pos)) return false;
        FeatureDebugLogger.incrementFeatureCount(context.getWorld().toServerWorld(), feature, context.getPlacedFeature());
        return true;
    };

    private enum Kind { COUNT, CONDITIONAL, SQUARE, HEIGHT_RANGE, RANDOM_OFFSET, HEIGHTMAP, OTHER }

    private static final ClassValue<Kind> KINDS = new ClassValue<>() {
        @Override
        protected Kind computeValue(Class<?> type) {
            if (AbstractConditionalPlacementModifier.class.isAssignableFrom(type)) return Kind.CONDITIONAL; // getPositions is final there
            if (type == CountPlacementModifier.class || type == NoiseBasedCountPlacementModifier.class
                    || type == NoiseThresholdCountPlacementModifier.class) return Kind.COUNT;
            if (type == SquarePlacementModifier.class) return Kind.SQUARE;
            if (type == HeightRangePlacementModifier.class) return Kind.HEIGHT_RANGE;
            if (type == RandomOffsetPlacementModifier.class) return Kind.RANDOM_OFFSET;
            if (type == HeightmapPlacementModifier.class) return Kind.HEIGHTMAP;
            return Kind.OTHER;
        }
    };

    public static boolean generate(PlacedFeature placed, FeaturePlacementContext context, Random random, BlockPos pos, Leaf leaf) {
        return walk(placed.placementModifiers(), 0, context, random, pos, placed.feature().value(), leaf);
    }

    private static boolean walk(List<PlacementModifier> modifiers, int index, FeaturePlacementContext context, Random random,
                                BlockPos pos, ConfiguredFeature<?, ?> feature, Leaf leaf) {
        if (index == modifiers.size()) return leaf.place(context, random, pos, feature);
        PlacementModifier modifier = modifiers.get(index);
        int next = index + 1;
        switch (KINDS.get(modifier.getClass())) {
            case COUNT -> {
                int count = ((CountModifierInvoker) modifier).middleearth$getCount(random, pos);
                boolean any = false;
                for (int i = 0; i < count; i++) {
                    if (walk(modifiers, next, context, random, pos, feature, leaf)) any = true;
                }
                return any;
            }
            case CONDITIONAL -> {
                return ((ConditionalModifierInvoker) modifier).middleearth$shouldPlace(context, random, pos)
                        && walk(modifiers, next, context, random, pos, feature, leaf);
            }
            case SQUARE -> {
                int x = random.nextInt(16) + pos.getX();
                int z = random.nextInt(16) + pos.getZ();
                return walk(modifiers, next, context, random, new BlockPos(x, pos.getY(), z), feature, leaf);
            }
            case HEIGHT_RANGE -> {
                int y = ((HeightRangeModifierAccessor) modifier).middleearth$height().get(random, context);
                return walk(modifiers, next, context, random, pos.withY(y), feature, leaf);
            }
            case RANDOM_OFFSET -> {
                RandomOffsetModifierAccessor offset = (RandomOffsetModifierAccessor) modifier;
                int x = pos.getX() + offset.middleearth$spreadXz().get(random);
                int y = pos.getY() + offset.middleearth$spreadY().get(random);
                int z = pos.getZ() + offset.middleearth$spreadXz().get(random);
                return walk(modifiers, next, context, random, new BlockPos(x, y, z), feature, leaf);
            }
            case HEIGHTMAP -> {
                int x = pos.getX();
                int z = pos.getZ();
                int y = context.getTopY(((HeightmapModifierAccessor) modifier).middleearth$heightmap(), x, z);
                return y > context.getBottomY() && walk(modifiers, next, context, random, new BlockPos(x, y, z), feature, leaf);
            }
            default -> {
                return throughStream(modifiers, next, context, random, modifier.getPositions(context, random, pos), feature, leaf);
            }
        }
    }

    // a modifier we don't know: its stream pushed through the rest of the chain, closed after, as flatMap does
    private static boolean throughStream(List<PlacementModifier> modifiers, int next, FeaturePlacementContext context, Random random,
                                         Stream<BlockPos> positions, ConfiguredFeature<?, ?> feature, Leaf leaf) {
        if (positions == null) return false;
        boolean[] any = new boolean[1];
        try (Stream<BlockPos> stream = positions) {
            stream.sequential().forEach(p -> {
                if (walk(modifiers, next, context, random, p, feature, leaf)) any[0] = true;
            });
        }
        return any[0];
    }
}
