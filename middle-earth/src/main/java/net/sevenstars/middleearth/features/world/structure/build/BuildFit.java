package net.sevenstars.middleearth.features.world.structure.build;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Whether a room can be built where an alcove stands, and what the work is: the rock to dig out (cells the room leaves
 * as air that are solid now), grouped in boxes ordered from the entrance inward so each touches ground already open,
 * and the holes to fill (cells the room makes solid that are open now), split into floor holes and wall or ceiling
 * breaches. The room may not reach into another piece of the settlement or come within COVER blocks of the surface.
 * Pure: the world is read through the lookups, so it is tested without a server.
 */
public final class BuildFit {
    /** the least rock left between a carved room's roof and the surface above it */
    public static final int COVER = 2;
    /** the side of a dig box, one clearing job */
    public static final int DIG_BOX = 4;

    /** a cell of the room as placed, in world coordinates; solid when the room puts a block there, block indexes the room's block list */
    public record Cell(int x, int y, int z, boolean solid, int block) {}

    public record Pos(int x, int y, int z) {}

    /** a box in world coordinates, both corners inclusive */
    public record Box(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        boolean overlaps(Box other) {
            return minX <= other.maxX && maxX >= other.minX && minY <= other.maxY && maxY >= other.minY && minZ <= other.maxZ && maxZ >= other.minZ;
        }

        boolean contains(int x, int y, int z) {
            return x >= minX && x <= maxX && y >= minY && y <= maxY && z >= minZ && z <= maxZ;
        }
    }

    /** one clearing job: the dig cells in a box of at most DIG_BOX a side */
    public record DigBox(Box bounds, List<Cell> cells) {}

    public interface Solid {
        boolean at(int x, int y, int z);
    }

    public interface SurfaceTop {
        /** the y of the highest solid block in the column */
        int at(int x, int z);
    }

    /** blocks that may not be dug or built over: placed by a player, or by another of the settlement's projects */
    public interface Owned {
        boolean at(int x, int y, int z);
    }

    /** whether a cell already holds the block the room puts there */
    public interface Built {
        boolean at(Cell cell);
    }

    public enum Check { FITS, REPLAN, REFUSED }

    /**
     * refused holds why it can't be built (null when it can); floorY is the row the builders stand in, entrance the
     * cell they come in by; floor holes lie under that row and are filled before the build, breaches during it
     */
    public record Plan(String refused, List<DigBox> digBoxes, List<Cell> floorHoles, List<Cell> breaches, int floorY, Pos entrance) {
        public boolean fits() {
            return refused == null;
        }

        public List<Cell> dig() {
            List<Cell> all = new ArrayList<>();
            for (DigBox box : digBoxes) all.addAll(box.cells());
            return all;
        }
    }

    private static final Comparator<Cell> LOWEST_FIRST = Comparator.comparingInt(Cell::y).thenComparingInt(Cell::x).thenComparingInt(Cell::z);
    private static final int[][] FACES = {{1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}};
    // grid boxes are counted from the room's low corner; each axis gets 21 bits, enough for any template
    private static final int BITS = 21, MASK = (1 << BITS) - 1;

    private BuildFit() {}

    /** replaced is the alcove the room grows from: it may overlap that, and only that, of the settlement's pieces */
    public static Plan plan(List<Cell> room, Box box, Box replaced, List<Box> others, Pos entrance, Solid solid, SurfaceTop surface) {
        String refused = refusal(box, replaced, others, surface);
        if (refused != null) return refuse(refused, entrance);
        int floorY = floorY(room, box);
        List<Cell> dig = new ArrayList<>();
        List<Cell> fill = new ArrayList<>();
        List<Cell> open = new ArrayList<>();
        for (Cell cell : room) {
            if (!box.contains(cell.x(), cell.y(), cell.z())) continue;
            boolean there = solid.at(cell.x(), cell.y(), cell.z());
            if (!cell.solid()) {
                // open cells under the floor (a template's empty bottom layer) are left as the world has them
                if (cell.y() < floorY) continue;
                if (there) dig.add(cell);
                else open.add(cell);
            } else if (!there) fill.add(cell);
        }
        List<DigBox> boxes = digBoxes(box, dig, open, entrance);
        if (boxes == null) return refuse("rock in the room can't be reached from the entrance at " + entrance, entrance);
        List<Cell> floorHoles = new ArrayList<>();
        List<Cell> breaches = new ArrayList<>();
        for (Cell cell : fill) (cell.y() == floorY - 1 ? floorHoles : breaches).add(cell);
        floorHoles.sort(LOWEST_FIRST);
        breaches.sort(LOWEST_FIRST);
        return new Plan(null, List.copyOf(boxes), List.copyOf(floorHoles), List.copyOf(breaches), floorY, entrance);
    }

    /**
     * before each stage: REFUSED when a cell of the work is owned by a player or a project, REPLAN when a cell still to
     * dig has opened (the opening may show a new breach), FITS otherwise. A hole already holding the room's own block
     * was patched as planned and passes, owned or not, so a project never trips on its own patches.
     */
    public static Check stillFits(Plan plan, Solid solid, Owned owned, Built built) {
        if (!plan.fits()) return Check.REFUSED;
        boolean opened = false;
        for (DigBox box : plan.digBoxes()) {
            for (Cell cell : box.cells()) {
                if (owned.at(cell.x(), cell.y(), cell.z())) return Check.REFUSED;
                opened |= !solid.at(cell.x(), cell.y(), cell.z());
            }
        }
        for (List<Cell> fills : List.of(plan.floorHoles(), plan.breaches())) {
            for (Cell cell : fills) if (owned.at(cell.x(), cell.y(), cell.z()) && !built.at(cell)) return Check.REFUSED;
        }
        return opened ? Check.REPLAN : Check.FITS;
    }

    // the lowest open row of the room standing on one of its solid cells; one over the box's bottom when none does
    private static int floorY(List<Cell> room, Box box) {
        Set<Pos> solidCells = new HashSet<>();
        for (Cell cell : room) if (cell.solid()) solidCells.add(new Pos(cell.x(), cell.y(), cell.z()));
        int floorY = Integer.MAX_VALUE;
        for (Cell cell : room) {
            if (!cell.solid() && box.contains(cell.x(), cell.y(), cell.z()) && solidCells.contains(new Pos(cell.x(), cell.y() - 1, cell.z()))) floorY = Math.min(floorY, cell.y());
        }
        return floorY == Integer.MAX_VALUE ? box.minY() + 1 : floorY;
    }

    private static String refusal(Box box, Box replaced, List<Box> others, SurfaceTop surface) {
        for (Box other : others) {
            if (!other.equals(replaced) && other.overlaps(box)) return "reaches into a piece at " + other;
        }
        for (int x : new int[]{box.minX(), (box.minX() + box.maxX()) / 2, box.maxX()}) {
            for (int z : new int[]{box.minZ(), (box.minZ() + box.maxZ()) / 2, box.maxZ()}) {
                if (box.maxY() + COVER >= surface.at(x, z)) return "comes within " + COVER + " blocks of the surface at " + x + " " + z;
            }
        }
        return null;
    }

    // the dig cells in grid boxes, in the order a walk from the entrance's box reaches them through boxes that are
    // open or dug before; null when a box with rock to dig is never reached
    private static List<DigBox> digBoxes(Box box, List<Cell> dig, List<Cell> open, Pos entrance) {
        Map<Long, List<Cell>> byBox = new LinkedHashMap<>();
        for (Cell cell : dig) byBox.computeIfAbsent(key(box, cell.x(), cell.y(), cell.z()), k -> new ArrayList<>()).add(cell);
        Set<Long> passable = new HashSet<>();
        for (Cell cell : open) passable.add(key(box, cell.x(), cell.y(), cell.z()));
        passable.addAll(byBox.keySet());
        long start = key(box, entrance.x(), entrance.y(), entrance.z());
        passable.add(start);
        List<DigBox> ordered = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        ArrayDeque<Long> queue = new ArrayDeque<>();
        queue.add(start);
        seen.add(start);
        while (!queue.isEmpty()) {
            long at = queue.poll();
            List<Cell> cells = byBox.get(at);
            if (cells != null) {
                cells.sort(LOWEST_FIRST);
                ordered.add(new DigBox(bounds(box, at), List.copyOf(cells)));
            }
            for (int[] face : FACES) {
                long next = offset(at, face);
                if (passable.contains(next) && seen.add(next)) queue.add(next);
            }
        }
        return ordered.size() == byBox.size() ? ordered : null;
    }

    private static long key(Box box, int x, int y, int z) {
        return pack(Math.floorDiv(x - box.minX(), DIG_BOX), Math.floorDiv(y - box.minY(), DIG_BOX), Math.floorDiv(z - box.minZ(), DIG_BOX));
    }

    private static long pack(int gx, int gy, int gz) {
        return ((long) (gx & MASK) << (2 * BITS)) | ((long) (gy & MASK) << BITS) | (gz & MASK);
    }

    private static int unpack(long key, int shift) {
        return ((int) (key >> shift) & MASK) << (32 - BITS) >> (32 - BITS);
    }

    private static long offset(long key, int[] face) {
        return pack(unpack(key, 2 * BITS) + face[0], unpack(key, BITS) + face[1], unpack(key, 0) + face[2]);
    }

    private static Box bounds(Box room, long key) {
        int x = room.minX() + unpack(key, 2 * BITS) * DIG_BOX, y = room.minY() + unpack(key, BITS) * DIG_BOX, z = room.minZ() + unpack(key, 0) * DIG_BOX;
        return new Box(x, y, z, Math.min(x + DIG_BOX - 1, room.maxX()), Math.min(y + DIG_BOX - 1, room.maxY()), Math.min(z + DIG_BOX - 1, room.maxZ()));
    }

    private static Plan refuse(String why, Pos entrance) {
        return new Plan(why, List.of(), List.of(), List.of(), entrance.y(), entrance);
    }
}
