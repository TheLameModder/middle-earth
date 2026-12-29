package net.sevenstars.middleearth.test;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.sevenstars.middleearth.features.generation.gen.structure.StructureGround;

import java.util.List;
import java.util.function.IntBinaryOperator;

/**
 * Setting buildings down on the ground: underground and raised pieces don't decide how far a building moves, a street
 * door gives a dug-in building its ground row, and a door is set by the ground in front of it.
 */
public class StructureGroundTests {
    // the top ground block everywhere
    private static final int GROUND = 64;
    private static final IntBinaryOperator FLAT = (x, z) -> GROUND;

    private static BlockBox box(int minY, int height) {
        return new BlockBox(0, minY, 0, 15, minY + height - 1, 15);
    }

    private static int median(List<BlockBox> boxes, int... groundYs) {
        return StructureGround.medianOffset(FLAT, boxes, IntArrayList.of(groundYs));
    }

    @GameTest
    public void buriedHallDoesNotLiftEntrance(TestContext context) {
        BlockBox entrance = box(GROUND, 12);
        BlockBox hall = box(GROUND - 40, 10);
        int median = median(List.of(entrance, hall), GROUND, GROUND - 40);
        context.assertEquals(0, median, "entrance on the ground over a deep hall");
        context.assertEquals(0, StructureGround.cap(median, false), "no move");
        context.complete();
    }

    @GameTest
    public void allUndergroundStaysPut(TestContext context) {
        BlockBox hall = box(GROUND - 40, 10);
        int median = median(List.of(hall), GROUND - 40);
        context.assertEquals(Integer.MIN_VALUE, median, "nothing sits on the ground");
        context.assertEquals(0, StructureGround.cap(median, false), "no move");
        context.complete();
    }

    @GameTest
    public void raisedPieceIsIgnored(TestContext context) {
        BlockBox tower = box(GROUND + 12, 8);
        BlockBox house = box(GROUND, 6);
        context.assertEquals(0, median(List.of(tower, house), GROUND + 12, GROUND), "only the house counts");
        context.complete();
    }

    @GameTest
    public void sunkEntranceStillSettles(TestContext context) {
        BlockBox entrance = box(GROUND - 3, 12);
        int median = median(List.of(entrance), GROUND - 3);
        context.assertEquals(3, median, "ground 3 over the ground row");
        context.assertEquals(3, StructureGround.cap(median, false), "moves up 3");
        context.complete();
    }

    @GameTest
    public void moveIsCapped(TestContext context) {
        context.assertEquals(StructureGround.MAX_FREE_MOVE, StructureGround.cap(10, false), "free-standing");
        context.assertEquals(StructureGround.MAX_DOOR_STEP, StructureGround.cap(10, true), "on a street");
        context.assertEquals(-StructureGround.MAX_FREE_MOVE, StructureGround.cap(-10, false), "downwards");
        context.complete();
    }

    private static final BlockPos ORIGIN = new BlockPos(100, GROUND - 4, 200);

    private static StructureGround.Jigsaw jigsaw(int x, int y, int z, Direction facing) {
        return new StructureGround.Jigsaw(ORIGIN.add(x, y, z), facing, Direction.UP, "minecraft:empty");
    }

    @GameTest
    public void streetDoorIsTheJigsawBesideTheJoint(TestContext context) {
        // a hold's entrance: a stair jigsaw low on the far side, the street door at row 5 on the east face
        List<StructureGround.Jigsaw> jigsaws = List.of(jigsaw(0, 2, 13, Direction.WEST), jigsaw(19, 5, 13, Direction.EAST));
        StructureGround.Door door = StructureGround.findDoor(jigsaws, ORIGIN, ORIGIN.getX() + 20, ORIGIN.getZ() + 13);
        context.assertTrue(door.exists(), "door found");
        context.assertEquals(5, door.row(), "door row");
        context.assertEquals(Direction.EAST, door.front(), "door faces the street");
        context.assertTrue(StructureGround.overFoundation(door), "a door at row 5 stands over a foundation");
        context.assertEquals(4, door.floorRow(), "a doorway jigsaw stands one over its floor");
        context.assertFalse(StructureGround.findDoor(jigsaws, ORIGIN, ORIGIN.getX() + 5, ORIGIN.getZ() + 5).exists(), "no door away from the joint");
        context.complete();
    }

    @GameTest
    public void lowestDoorWinsATie(TestContext context) {
        List<StructureGround.Jigsaw> jigsaws = List.of(jigsaw(4, 3, 0, Direction.NORTH), jigsaw(4, 1, 0, Direction.NORTH));
        context.assertEquals(1, StructureGround.findDoor(jigsaws, ORIGIN, ORIGIN.getX() + 4, ORIGIN.getZ() - 1).row(), "lowest");
        context.complete();
    }

    @GameTest
    public void houseDoorIsNotAFoundation(TestContext context) {
        List<StructureGround.Jigsaw> jigsaws = List.of(jigsaw(4, 1, 0, Direction.NORTH));
        StructureGround.Door door = StructureGround.findDoor(jigsaws, ORIGIN, ORIGIN.getX() + 4, ORIGIN.getZ() - 1);
        context.assertFalse(StructureGround.overFoundation(door), "a door at row 1 is an ordinary house door");
        context.assertEquals(0, door.floorRow(), "its floor is row 0");
        StructureGround.Door ground = StructureGround.findDoor(List.of(jigsaw(4, 0, 0, Direction.NORTH)), ORIGIN, ORIGIN.getX() + 4, ORIGIN.getZ() - 1);
        context.assertEquals(0, ground.floorRow(), "a door at row 0 never puts the floor under the template");
        context.complete();
    }

    @GameTest
    public void anchorFacingDownLooksOutAlongItsTop(TestContext context) {
        StructureGround.Jigsaw anchor = new StructureGround.Jigsaw(ORIGIN.add(12, 0, 1), Direction.DOWN, Direction.NORTH, "middle-earth:wlr/woodland_realm_hall");
        StructureGround.Door door = StructureGround.findAnchor(List.of(anchor), ORIGIN, "middle-earth:wlr/woodland_realm_hall");
        context.assertTrue(door.exists(), "anchor found");
        context.assertEquals(Direction.NORTH, door.front(), "out along the top");
        context.assertEquals(0, door.floorRow(), "a jigsaw set in the floor is the floor");
        context.assertFalse(StructureGround.findAnchor(List.of(anchor), ORIGIN, "middle-earth:other").exists(), "no other name");
        context.complete();
    }

    @GameTest
    public void frontOffsetReadsTheGroundOutsideTheDoor(TestContext context) {
        // flat street at GROUND, the door's ground row on it
        context.assertEquals(0, StructureGround.frontOffset(FLAT, 0, 0, Direction.EAST, GROUND), "level with the street");
        // ground falling away to the east, 1 per block: the median of the four cells out is 2.5 down, read as -2
        IntBinaryOperator falling = (x, z) -> GROUND - x;
        context.assertEquals(-2, StructureGround.frontOffset(falling, 0, 0, Direction.EAST, GROUND), "falling ground");
        // a hold whose footprint median says sunk 4 is still level with its street at the door
        BlockBox entrance = new BlockBox(0, GROUND - 4, 0, 19, GROUND + 11, 27);
        context.assertEquals(4, median(List.of(entrance), GROUND - 4), "row 0 would read 4 sunk");
        context.assertEquals(0, StructureGround.frontOffset(FLAT, 20, 13, Direction.EAST, GROUND), "the door row reads level");
        context.complete();
    }
}
