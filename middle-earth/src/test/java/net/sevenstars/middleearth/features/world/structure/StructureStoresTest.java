package net.sevenstars.middleearth.features.world.structure;

import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.resources.datas.structure_features.StructureFeatureData.Store;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.function.UnaryOperator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StructureStoresTest {
    private static final Identifier ROOM = Identifier.of("middle-earth", "test/room");
    private static final BlockPos ORIGIN = new BlockPos(100, 64, 200);
    private static final UnaryOperator<BlockPos> TO_WORLD = pos -> pos.add(ORIGIN);
    private static final BlockPos CHEST = new BlockPos(1, 1, 1), BARREL = new BlockPos(3, 1, 1), ANVIL = new BlockPos(2, 1, 2);

    private static List<Store> inferred() {
        return List.of(new Store(CHEST.add(ORIGIN), Store.Kind.STOCKROOM, List.of(), Optional.empty()),
                new Store(BARREL.add(ORIGIN), Store.Kind.WORKSHOP, List.of(), Optional.empty()));
    }

    private static StructureStores.Entry set(BlockPos pos, Store.Kind kind, BlockPos station) {
        return new StructureStores.Entry(pos, Optional.of(kind), List.of(Identifier.of("middle-earth", "goods/metal")), Optional.ofNullable(station), false);
    }

    private static List<Store> merge(List<StructureStores.Entry> entries, List<String> skipped) {
        return StructureStores.merge(ROOM, entries, TO_WORLD, inferred(), skipped::add);
    }

    @Test
    void noEntriesLeaveTheGuessAlone() {
        assertEquals(inferred(), merge(List.of(), new ArrayList<>()));
    }

    @Test
    void anEntryOnAGuessedStoreReplacesItInPlaceWithItsStationPlacedToo() {
        List<Store> merged = merge(List.of(set(BARREL, Store.Kind.WORKSHOP, ANVIL)), new ArrayList<>());
        assertEquals(2, merged.size());
        Store barrel = merged.get(1);
        assertEquals(BARREL.add(ORIGIN), barrel.pos());
        assertEquals(Optional.of(ANVIL.add(ORIGIN)), barrel.station());
        assertEquals(1, barrel.goods().size());
    }

    @Test
    void removeDropsTheGuess() {
        List<Store> merged = merge(List.of(new StructureStores.Entry(CHEST, Optional.empty(), List.of(), Optional.empty(), true)), new ArrayList<>());
        assertEquals(1, merged.size());
        assertEquals(BARREL.add(ORIGIN), merged.getFirst().pos());
    }

    @Test
    void slotsAndAnchorsAreAddedWhereNoContainerIs() {
        BlockPos empty = new BlockPos(5, 1, 5);
        List<Store> merged = merge(List.of(set(empty, Store.Kind.SLOT, null), set(empty.up(), Store.Kind.ANCHOR, null)), new ArrayList<>());
        assertEquals(4, merged.size());
    }

    @Test
    void aGoodsEntryOnNoContainerIsSkippedAndReported() {
        List<String> skipped = new ArrayList<>();
        List<Store> merged = merge(List.of(set(new BlockPos(5, 1, 5), Store.Kind.WAREHOUSE, null)), skipped);
        assertEquals(inferred(), merged);
        assertEquals(1, skipped.size());
        assertTrue(skipped.getFirst().contains(ROOM.toString()));
    }
}
