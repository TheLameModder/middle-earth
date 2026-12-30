package net.sevenstars.middleearth.registries.content.structurefeatures;

import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.features.npcs.classes.data.StationKind;
import net.sevenstars.middleearth.resources.datas.structure_features.StructureFeatureData.Store;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Guesses what each container in a template is for, as the fallback for rooms without a stores overlay.
 * A container serves the nearest primary bench within reach (Chebyshev), else the nearest helper, else it is a stockroom.
 * Ties at the same distance go to the lower station position (x, then y, then z), so the guess is repeatable.
 * Containers a bed already owns, and campfires, are left out; goods stay empty, meaning any.
 */
public final class StoreInference {
    public static final int REACH = 6;

    public enum Role { PRIMARY, HELPER }

    public record Anchor(BlockPos pos, Role role) {}

    private static final Set<StationKind> PRIMARY = EnumSet.of(StationKind.FORGE, StationKind.ARTISAN_TABLE, StationKind.WORKBENCH,
            StationKind.OVEN, StationKind.CROCKPOT, StationKind.KEG, StationKind.LOOM, StationKind.STONECUTTER, StationKind.FLETCHING,
            StationKind.DRYING_RACK, StationKind.SPIT, StationKind.GRILLE, StationKind.FURNACE);
    private static final Set<StationKind> HELPER = EnumSet.of(StationKind.GRINDSTONE, StationKind.HEARTH);
    // Blocks that help at a bench without being one; an anvil counts as the forge for smiths but only helps a store
    private static final List<String> HELPER_BLOCKS = List.of("anvil", "bellows", "quenching_barrel");

    private static final Comparator<BlockPos> POSITION_ORDER = Comparator.comparingInt(BlockPos::getX)
            .thenComparingInt(BlockPos::getY).thenComparingInt(BlockPos::getZ);

    private StoreInference() {}

    /** The role a block plays for nearby stores, by its id path and the station kind it scans as; null if none. */
    public static @Nullable Role roleOf(String blockPath, @Nullable StationKind kind) {
        for(String helper : HELPER_BLOCKS) {
            if(blockPath.equals(helper) || blockPath.endsWith("_" + helper))
                return Role.HELPER;
        }
        if(kind == null)
            return null;
        if(PRIMARY.contains(kind))
            return Role.PRIMARY;
        return HELPER.contains(kind) ? Role.HELPER : null;
    }

    /** The guessed stores for the containers, leaving out the excluded ones (bed stores and fires). */
    public static List<Store> infer(List<BlockPos> containers, Collection<BlockPos> excluded, List<Anchor> anchors) {
        List<Store> stores = new ArrayList<>();
        for(BlockPos container : containers) {
            if(excluded.contains(container))
                continue;
            BlockPos station = nearest(container, anchors, Role.PRIMARY);
            if(station == null)
                station = nearest(container, anchors, Role.HELPER);
            stores.add(station == null
                    ? new Store(container, Store.Kind.STOCKROOM, List.of(), Optional.empty())
                    : new Store(container, Store.Kind.WORKSHOP, List.of(), Optional.of(station)));
        }
        return stores;
    }

    private static @Nullable BlockPos nearest(BlockPos container, List<Anchor> anchors, Role role) {
        BlockPos best = null;
        int bestDistance = REACH + 1;
        for(Anchor anchor : anchors) {
            if(anchor.role() != role)
                continue;
            int distance = chebyshev(container, anchor.pos());
            if(distance < bestDistance || (distance == bestDistance && best != null && POSITION_ORDER.compare(anchor.pos(), best) < 0)) {
                best = anchor.pos();
                bestDistance = distance;
            }
        }
        return best;
    }

    static int chebyshev(BlockPos a, BlockPos b) {
        return Math.max(Math.abs(a.getX() - b.getX()), Math.max(Math.abs(a.getY() - b.getY()), Math.abs(a.getZ() - b.getZ())));
    }
}
