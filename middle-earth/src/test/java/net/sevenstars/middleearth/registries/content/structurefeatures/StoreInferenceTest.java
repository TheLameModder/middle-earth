package net.sevenstars.middleearth.registries.content.structurefeatures;

import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.features.npcs.classes.data.StationKind;
import net.sevenstars.middleearth.registries.content.structurefeatures.StoreInference.Anchor;
import net.sevenstars.middleearth.registries.content.structurefeatures.StoreInference.Role;
import net.sevenstars.middleearth.resources.datas.structure_features.StructureFeatureData.Store;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

// The fallback store guess: on the arms_forge room's layout, plus the edge rules.
class StoreInferenceTest {
    private static final BlockPos FORGE = new BlockPos(1, 2, 5);
    private static final BlockPos TABLE = new BlockPos(2, 2, 1);

    private static List<Anchor> armsForge() {
        return List.of(
                new Anchor(FORGE, Role.PRIMARY), new Anchor(new BlockPos(1, 3, 5), Role.PRIMARY),
                new Anchor(TABLE, Role.PRIMARY), new Anchor(new BlockPos(3, 2, 1), Role.PRIMARY),
                new Anchor(new BlockPos(1, 2, 4), Role.HELPER), new Anchor(new BlockPos(1, 2, 6), Role.HELPER),
                new Anchor(new BlockPos(3, 2, 4), Role.HELPER), new Anchor(new BlockPos(3, 2, 7), Role.HELPER),
                new Anchor(new BlockPos(5, 2, 1), Role.HELPER));
    }

    private static Store workshop(BlockPos pos, BlockPos station) {
        return new Store(pos, Store.Kind.WORKSHOP, List.of(), Optional.of(station));
    }

    @Test
    void armsForgeTiesMatchTheReplay() {
        List<BlockPos> containers = List.of(new BlockPos(1, 2, 2), new BlockPos(1, 2, 3), new BlockPos(1, 2, 9),
                new BlockPos(2, 2, 10), new BlockPos(3, 2, 10));
        List<Store> expected = List.of(workshop(new BlockPos(1, 2, 2), TABLE), workshop(new BlockPos(1, 2, 3), FORGE),
                workshop(new BlockPos(1, 2, 9), FORGE), workshop(new BlockPos(2, 2, 10), FORGE), workshop(new BlockPos(3, 2, 10), FORGE));
        assertEquals(expected, StoreInference.infer(containers, Set.of(), armsForge()));
    }

    @Test
    void aHelperServesOnlyWhenNoPrimaryIsInReach() {
        BlockPos anvil = new BlockPos(0, 0, 3);
        List<Anchor> anchors = List.of(new Anchor(anvil, Role.HELPER), new Anchor(new BlockPos(0, 0, 20), Role.PRIMARY));
        assertEquals(List.of(workshop(BlockPos.ORIGIN, anvil)), StoreInference.infer(List.of(BlockPos.ORIGIN), Set.of(), anchors));
    }

    @Test
    void nothingWithinSixMakesAStockroom() {
        List<Anchor> anchors = List.of(new Anchor(new BlockPos(7, 0, 0), Role.PRIMARY));
        assertEquals(List.of(new Store(BlockPos.ORIGIN, Store.Kind.STOCKROOM, List.of(), Optional.empty())),
                StoreInference.infer(List.of(BlockPos.ORIGIN), Set.of(), anchors));
        List<Anchor> atReach = List.of(new Anchor(new BlockPos(6, 6, -6), Role.PRIMARY));
        assertEquals(Store.Kind.WORKSHOP, StoreInference.infer(List.of(BlockPos.ORIGIN), Set.of(), atReach).getFirst().kind());
    }

    @Test
    void bedStoresAndFiresAreLeftOut() {
        BlockPos bedStore = new BlockPos(1, 0, 0);
        BlockPos fire = new BlockPos(2, 0, 0);
        List<Store> stores = StoreInference.infer(List.of(bedStore, fire, BlockPos.ORIGIN), Set.of(bedStore, fire), List.of());
        assertEquals(1, stores.size());
        assertEquals(BlockPos.ORIGIN, stores.getFirst().pos());
    }

    @Test
    void rolesComeFromTheBlockFirstThenTheStationKind() {
        assertEquals(Role.HELPER, StoreInference.roleOf("anvil", StationKind.FORGE));
        assertEquals(Role.HELPER, StoreInference.roleOf("chipped_anvil", StationKind.FORGE));
        assertEquals(Role.HELPER, StoreInference.roleOf("refinery_bellows", null));
        assertEquals(Role.HELPER, StoreInference.roleOf("quenching_barrel", null));
        assertEquals(Role.PRIMARY, StoreInference.roleOf("forge", StationKind.FORGE));
        assertEquals(Role.HELPER, StoreInference.roleOf("grindstone", StationKind.GRINDSTONE));
        assertNull(StoreInference.roleOf("wood_pile", StationKind.WOOD_PILE));
        assertNull(StoreInference.roleOf("lectern", StationKind.LECTERN));
        assertNull(StoreInference.roleOf("stone", null));
    }
}
