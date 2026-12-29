package net.sevenstars.middleearth.features.world.structure.build;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BuildFitTest {
    private static final BuildFit.Box ROOM = new BuildFit.Box(0, 10, 0, 4, 13, 4);
    private static final BuildFit.Box ALCOVE = new BuildFit.Box(0, 10, 0, 2, 12, 2);
    private static final BuildFit.Pos DOOR = new BuildFit.Pos(0, 11, 2);
    private static final BuildFit.SurfaceTop DEEP = (x, z) -> 60;
    private static final BuildFit.Solid ROCK = (x, y, z) -> true;
    private static final BuildFit.Owned NOBODY = (x, y, z) -> false;
    private static final BuildFit.Built UNBUILT = cell -> false;
    private static final int STONE = 0, AIR = 1;

    // a 5x4x5 room: a solid floor at y 10 and roof at y 13, walls round the edge, air inside
    private static List<BuildFit.Cell> room(int maxX) {
        List<BuildFit.Cell> cells = new ArrayList<>();
        for (int x = 0; x <= maxX; x++)
            for (int y = 10; y <= 13; y++)
                for (int z = 0; z <= 4; z++) {
                    boolean edge = y == 10 || y == 13 || x == 0 || x == maxX || z == 0 || z == 4;
                    cells.add(new BuildFit.Cell(x, y, z, edge, edge ? STONE : AIR));
                }
        return cells;
    }

    private static BuildFit.Plan plan(BuildFit.Solid solid) {
        return BuildFit.plan(room(4), ROOM, ALCOVE, List.of(ALCOVE), DOOR, solid, DEEP);
    }

    @Test
    void solidRockIsDugWhereTheRoomIsOpen() {
        BuildFit.Plan plan = plan(ROCK);
        assertTrue(plan.fits());
        assertEquals(3 * 2 * 3, plan.dig().size());
        assertTrue(plan.floorHoles().isEmpty() && plan.breaches().isEmpty());
        for (BuildFit.Cell cell : plan.dig()) assertFalse(cell.solid());
        assertEquals(11, plan.floorY());
        assertEquals(DOOR, plan.entrance());
    }

    @Test
    void anEmptyLayerUnderTheFloorIsNeitherDugNorTheFloor() {
        List<BuildFit.Cell> cells = new ArrayList<>(room(4));
        for (int x = 0; x <= 4; x++) for (int z = 0; z <= 4; z++) cells.add(new BuildFit.Cell(x, 9, z, false, AIR));
        BuildFit.Box deeper = new BuildFit.Box(0, 9, 0, 4, 13, 4);
        BuildFit.Plan plan = BuildFit.plan(cells, deeper, ALCOVE, List.of(), DOOR, ROCK, DEEP);
        assertTrue(plan.fits());
        assertEquals(11, plan.floorY());
        for (BuildFit.Cell cell : plan.dig()) assertTrue(cell.y() >= plan.floorY());
        assertEquals(3 * 2 * 3, plan.dig().size());
    }

    @Test
    void digBoxesAreSmallAndEachTouchesTheDoorOrAnEarlierOne() {
        BuildFit.Box wide = new BuildFit.Box(0, 10, 0, 12, 13, 4);
        BuildFit.Plan plan = BuildFit.plan(room(12), wide, ALCOVE, List.of(), DOOR, ROCK, DEEP);
        assertTrue(plan.fits());
        assertTrue(plan.digBoxes().size() > 1);
        Set<BuildFit.Box> before = new HashSet<>();
        for (BuildFit.DigBox box : plan.digBoxes()) {
            BuildFit.Box b = box.bounds();
            assertTrue(b.maxX() - b.minX() < BuildFit.DIG_BOX && b.maxY() - b.minY() < BuildFit.DIG_BOX && b.maxZ() - b.minZ() < BuildFit.DIG_BOX);
            for (BuildFit.Cell cell : box.cells()) assertTrue(b.contains(cell.x(), cell.y(), cell.z()));
            boolean holdsDoor = b.contains(DOOR.x(), DOOR.y(), DOOR.z());
            assertTrue(holdsDoor || before.stream().anyMatch(other -> touches(other, b)), "box " + b + " touches neither the door nor a box before it");
            before.add(b);
        }
        assertEquals(11 * 2 * 3, plan.dig().size());
    }

    private static boolean touches(BuildFit.Box a, BuildFit.Box b) {
        int gaps = 0;
        if (a.maxX() + 1 == b.minX() || b.maxX() + 1 == a.minX()) gaps++;
        else if (a.maxX() < b.minX() || b.maxX() < a.minX()) return false;
        if (a.maxY() + 1 == b.minY() || b.maxY() + 1 == a.minY()) gaps++;
        else if (a.maxY() < b.minY() || b.maxY() < a.minY()) return false;
        if (a.maxZ() + 1 == b.minZ() || b.maxZ() + 1 == a.minZ()) gaps++;
        else if (a.maxZ() < b.minZ() || b.maxZ() < a.minZ()) return false;
        return gaps == 1;
    }

    @Test
    void rockOutOfReachRefuses() {
        BuildFit.Pos farDoor = new BuildFit.Pos(40, 11, 40);
        BuildFit.Plan plan = BuildFit.plan(room(4), ROOM, ALCOVE, List.of(), farDoor, ROCK, DEEP);
        assertFalse(plan.fits());
        assertNotNull(plan.refused());
    }

    @Test
    void holesUnderTheFloorAreFloorHolesAndTheRestBreaches() {
        BuildFit.Solid breached = (x, y, z) -> !((y == 10 && x == 2 && z >= 1 && z <= 3) || (y == 12 && x == 4 && z == 2));
        BuildFit.Plan plan = plan(breached);
        assertEquals(3, plan.floorHoles().size());
        for (BuildFit.Cell cell : plan.floorHoles()) {
            assertTrue(cell.solid());
            assertEquals(plan.floorY() - 1, cell.y());
            assertEquals(STONE, cell.block());
        }
        assertEquals(1, plan.breaches().size());
        assertEquals(12, plan.breaches().getFirst().y());
    }

    @Test
    void anotherPieceInTheWayRefuses() {
        BuildFit.Box hall = new BuildFit.Box(4, 10, 4, 9, 14, 9);
        BuildFit.Plan plan = BuildFit.plan(room(4), ROOM, ALCOVE, List.of(ALCOVE, hall), DOOR, ROCK, DEEP);
        assertFalse(plan.fits());
        assertTrue(plan.digBoxes().isEmpty());
    }

    @Test
    void tooCloseToTheSurfaceRefuses() {
        BuildFit.SurfaceTop shallow = (x, z) -> ROOM.maxY() + BuildFit.COVER;
        assertFalse(BuildFit.plan(room(4), ROOM, ALCOVE, List.of(), DOOR, ROCK, shallow).fits());
        BuildFit.SurfaceTop enough = (x, z) -> ROOM.maxY() + BuildFit.COVER + 1;
        assertTrue(BuildFit.plan(room(4), ROOM, ALCOVE, List.of(), DOOR, ROCK, enough).fits());
    }

    @Test
    void stillFitsUntilSomeoneBuildsOrDigsInTheWay() {
        BuildFit.Plan plan = plan((x, y, z) -> !(y == 10 && x == 2 && z == 2));
        assertEquals(BuildFit.Check.FITS, BuildFit.stillFits(plan, ROCK, NOBODY, UNBUILT));
        BuildFit.Cell dig = plan.dig().getFirst();
        BuildFit.Owned player = (x, y, z) -> x == dig.x() && y == dig.y() && z == dig.z();
        assertEquals(BuildFit.Check.REFUSED, BuildFit.stillFits(plan, ROCK, player, UNBUILT));
        BuildFit.Solid dugOne = (x, y, z) -> !(x == dig.x() && y == dig.y() && z == dig.z());
        assertEquals(BuildFit.Check.REPLAN, BuildFit.stillFits(plan, dugOne, NOBODY, UNBUILT));
        BuildFit.Cell hole = plan.floorHoles().getFirst();
        BuildFit.Owned onTheHole = (x, y, z) -> x == hole.x() && y == hole.y() && z == hole.z();
        assertEquals(BuildFit.Check.REFUSED, BuildFit.stillFits(plan, ROCK, onTheHole, UNBUILT));
    }

    @Test
    void aHolePatchedAsPlannedPassesThoughTheSettlementPlacedIt() {
        BuildFit.Plan plan = plan((x, y, z) -> !(y == 10 && x == 2 && z == 2));
        BuildFit.Cell hole = plan.floorHoles().getFirst();
        BuildFit.Owned patched = (x, y, z) -> x == hole.x() && y == hole.y() && z == hole.z();
        BuildFit.Built asPlanned = cell -> cell.equals(hole);
        assertEquals(BuildFit.Check.FITS, BuildFit.stillFits(plan, ROCK, patched, asPlanned));
        BuildFit.Cell dig = plan.dig().getFirst();
        BuildFit.Owned onADig = (x, y, z) -> x == dig.x() && y == dig.y() && z == dig.z();
        assertEquals(BuildFit.Check.REFUSED, BuildFit.stillFits(plan, ROCK, onADig, cell -> true));
    }
}
