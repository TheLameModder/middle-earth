package net.sevenstars.middleearth.features.generation.gen.structure;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.ints.IntList;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.block.JigsawBlock;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.resource.SynchronousResourceReloader;
import net.minecraft.structure.JigsawJunction;
import net.minecraft.structure.PoolStructurePiece;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.structure.StructureTemplateManager;
import net.minecraft.structure.pool.SinglePoolElement;
import net.minecraft.structure.pool.StructurePool;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.Heightmap;
import net.minecraft.world.gen.structure.Structure;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.generation.caves.LongbeardMine;
import org.jetbrains.annotations.Nullable;

import java.io.Reader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntBinaryOperator;

/**
 * Sets surface buildings down on the ground they stand on. Each template has a ground row, the row that belongs at the
 * natural surface (its top ground block). That row is, in order:
 * <ol>
 *     <li>the row data/middle-earth/structure_ground.json gives the template;</li>
 *     <li>for a rigid piece hung off a terrain-following piece (a street), one under its door. The door is the piece's
 *     horizontal jigsaw whose front cell is the junction to the street; vanilla puts that jigsaw in the first air over
 *     the ground. With more than one street junction the lowest door counts, and the row is never under row 0;</li>
 *     <li>row 0.</li>
 * </ol>
 * A start named with a ground anchor takes, between the first two, the row of the anchor's floor: the anchor's own
 * row when it is set in the floor (facing up or down), else the row under it.
 * After a structure is planned, its rigid pieces are grouped into buildings (rigid pieces that touch move together).
 * A building whose door stands over a foundation (a dug-in hold) is set by the ground in front of its door, as is a
 * start named with a ground anchor. A template with a json row keeps that row and is never set by its door. Any other
 * building moves to the median ground under it. A building joined to a street moves at most MAX_DOOR_STEP, a
 * free-standing one at most MAX_FREE_MOVE. An anchored start that would need more than that doesn't fit the site.
 */
public final class StructureGround implements ModInitializer {
    private static final String FILE = "structure_ground.json";
    public static final int MAX_DOOR_STEP = 2;
    public static final int MAX_FREE_MOVE = 6;
    private static final int SAMPLE_STEP = 2;
    /** how many cells out in front of a door the ground is read */
    public static final int FRONT_CELLS = 4;
    // a door this many rows over its template's bottom stands over a foundation
    private static final int FOUNDATION_DOOR_ROW = 2;
    // a piece whose ground row is this far over the ground under it is held up on purpose (stilts, a tree, a bridge)
    private static final int RAISED = 8;
    // a piece whose top lies this far under the ground is underground (a hold's halls, a burrow) and doesn't sit on it;
    // it still moves with the building it touches, so its corridors stay joined
    private static final int BURIED = 4;
    // door shapes are few (templates x rotations x street joints), so the cache only guards against a runaway
    private static final int DOOR_CACHE_LIMIT = 4096;
    /** dev switch for the structure survey; on by default */
    public static volatile boolean settleBuildings = !Boolean.getBoolean("me.noSettle");

    private static volatile Map<Identifier, Integer> rows = Map.of();
    private static final Map<DoorKey, Door> doors = new ConcurrentHashMap<>();
    private static final Set<Identifier> warned = ConcurrentHashMap.newKeySet();

    /**
     * a door, relative to its piece's position: the cell of its jigsaw, the way out, and whether the jigsaw is set in
     * the floor (facing up or down) rather than standing in the doorway over it
     */
    public record Door(int dx, int row, int dz, Direction front, boolean inFloor) {
        public static final Door NONE = new Door(0, Integer.MIN_VALUE, 0, Direction.NORTH, false);

        public boolean exists() {
            return row != Integer.MIN_VALUE;
        }

        /** the template row of the floor at this door: the jigsaw's own row when set in the floor, else the row under it */
        public int floorRow() {
            return Math.max(0, inFloor ? row : row - 1);
        }
    }

    /** a jigsaw block in world space, for the door search */
    public record Jigsaw(BlockPos pos, Direction facing, Direction top, String name) {}

    private record DoorKey(Identifier template, BlockRotation rotation, int dx, int dz, String anchor) {}

    @Override
    public void onInitialize() {
        ResourceLoader.get(ResourceType.SERVER_DATA).registerReloader(MiddleEarth.id("structure_ground"),
                (SynchronousResourceReloader) StructureGround::load);
    }

    private static void load(ResourceManager manager) {
        Map<Identifier, Integer> loaded = new HashMap<>();
        for (Resource file : manager.getAllResources(MiddleEarth.id(FILE))) {
            try (Reader reader = file.getReader()) {
                JsonElement parsed = JsonParser.parseReader(reader);
                if (!parsed.isJsonObject() || !parsed.getAsJsonObject().has("ground_rows")) continue;
                JsonObject entries = parsed.getAsJsonObject().getAsJsonObject("ground_rows");
                for (Map.Entry<String, JsonElement> entry : entries.entrySet()) {
                    Identifier id = Identifier.tryParse(entry.getKey());
                    if (id != null) loaded.put(id, entry.getValue().getAsInt());
                }
            } catch (Exception exception) {
                MiddleEarth.LOGGER.logWarn("Couldn't read structure ground rows from " + file.getPackId() + ": " + exception);
            }
        }
        rows = Map.copyOf(loaded);
        doors.clear();
        warned.clear();
    }

    @Nullable
    private static Identifier template(PoolStructurePiece piece) {
        if (piece.getPoolElement() instanceof SinglePoolElement single) return single.location.left().orElse(null);
        return null;
    }

    /** the template row that belongs at ground level */
    public static int groundRow(PoolStructurePiece piece, StructureTemplateManager manager) {
        Identifier id = template(piece);
        if (id == null) return 0;
        Integer manual = rows.get(id);
        if (manual != null) return manual;
        Door door = streetDoor(piece, id, manager);
        return door.exists() ? door.floorRow() : 0;
    }

    /** the ground row of an anchored start: the json row, else the anchor's floor row, else as for any piece */
    public static int anchorGroundRow(PoolStructurePiece piece, StructureTemplateManager manager, String anchor) {
        Identifier id = template(piece);
        if (id == null) return 0;
        Integer manual = rows.get(id);
        if (manual != null) return manual;
        Door door = anchorDoor(piece, manager, anchor);
        return door.exists() ? door.floorRow() : groundRow(piece, manager);
    }

    /** the world y of an anchored start's ground row */
    public static int anchorGroundY(PoolStructurePiece piece, StructureTemplateManager manager, String anchor) {
        return piece.getBoundingBox().getMinY() + anchorGroundRow(piece, manager, anchor);
    }

    /** whether structure_ground.json pins the piece's ground row, so it is set by the ground under it, never by a door */
    public static boolean pinned(PoolStructurePiece piece) {
        Identifier id = template(piece);
        return id != null && rows.containsKey(id);
    }

    /** the world y of the piece's ground row */
    public static int groundY(PoolStructurePiece piece, StructureTemplateManager manager) {
        return piece.getBoundingBox().getMinY() + groundRow(piece, manager);
    }

    /** the piece's lowest door onto a street, or NONE */
    public static Door streetDoor(PoolStructurePiece piece, StructureTemplateManager manager) {
        Identifier id = template(piece);
        return id == null ? Door.NONE : streetDoor(piece, id, manager);
    }

    private static Door streetDoor(PoolStructurePiece piece, Identifier id, StructureTemplateManager manager) {
        Door lowest = Door.NONE;
        boolean street = false;
        for (JigsawJunction junction : piece.getJunctions()) {
            if (junction.getDestProjection() != StructurePool.Projection.TERRAIN_MATCHING) continue;
            street = true;
            Door door = door(piece, id, manager, junction.getSourceX(), junction.getSourceZ(), "");
            if (door.exists() && (!lowest.exists() || door.row() < lowest.row())) lowest = door;
        }
        if (street && !lowest.exists() && warned.add(id))
            MiddleEarth.LOGGER.logWarn("Structure template " + id + " joins a street with no jigsaw beside the joint; its ground row stays at 0");
        return lowest;
    }

    /** the piece's jigsaw named anchor, as a door, or NONE */
    public static Door anchorDoor(PoolStructurePiece piece, StructureTemplateManager manager, String anchor) {
        Identifier id = template(piece);
        if (id == null) return Door.NONE;
        Door door = door(piece, id, manager, 0, 0, anchor);
        if (!door.exists() && warned.add(id))
            MiddleEarth.LOGGER.logWarn("Structure template " + id + " has no jigsaw named " + anchor + " for its ground anchor");
        return door;
    }

    // the door shape is the same for every piece of a template, rotation and joint, so it is looked up once
    private static Door door(PoolStructurePiece piece, Identifier id, StructureTemplateManager manager, int jointX, int jointZ, String anchor) {
        BlockPos pos = piece.getPos();
        boolean byName = !anchor.isEmpty();
        DoorKey key = new DoorKey(id, piece.getRotation(), byName ? 0 : jointX - pos.getX(), byName ? 0 : jointZ - pos.getZ(), anchor);
        Door door = doors.get(key);
        if (door != null) return door;
        List<Jigsaw> jigsaws = jigsaws(piece, manager);
        door = byName ? findAnchor(jigsaws, pos, anchor) : findDoor(jigsaws, pos, jointX, jointZ);
        if (doors.size() >= DOOR_CACHE_LIMIT) doors.clear();
        doors.putIfAbsent(key, door);
        return door;
    }

    private static List<Jigsaw> jigsaws(PoolStructurePiece piece, StructureTemplateManager manager) {
        List<Jigsaw> out = new ArrayList<>();
        for (StructureTemplate.JigsawBlockInfo info : piece.getPoolElement().getStructureBlockInfos(manager, piece.getPos(), piece.getRotation(), Random.create(0))) {
            out.add(new Jigsaw(info.info().pos(), JigsawBlock.getFacing(info.info().state()), JigsawBlock.getRotation(info.info().state()), info.name().toString()));
        }
        return out;
    }

    /** the lowest horizontal jigsaw whose front cell is the joint, relative to pos; NONE if there is none */
    public static Door findDoor(List<Jigsaw> jigsaws, BlockPos pos, int jointX, int jointZ) {
        Door best = Door.NONE;
        for (Jigsaw jigsaw : jigsaws) {
            if (jigsaw.facing().getAxis().isVertical()) continue;
            BlockPos front = jigsaw.pos().offset(jigsaw.facing());
            if (front.getX() != jointX || front.getZ() != jointZ) continue;
            int row = jigsaw.pos().getY() - pos.getY();
            if (!best.exists() || row < best.row()) best = relative(jigsaw, pos, jigsaw.facing(), false);
        }
        return best;
    }

    /** the lowest jigsaw named anchor, facing out where it faces (or where its top points, for one facing up or down) */
    public static Door findAnchor(List<Jigsaw> jigsaws, BlockPos pos, String anchor) {
        Door best = Door.NONE;
        for (Jigsaw jigsaw : jigsaws) {
            if (!jigsaw.name().equals(anchor)) continue;
            int row = jigsaw.pos().getY() - pos.getY();
            Direction out = jigsaw.facing().getAxis().isVertical() ? jigsaw.top() : jigsaw.facing();
            if (!best.exists() || row < best.row()) best = relative(jigsaw, pos, out, jigsaw.facing().getAxis().isVertical());
        }
        return best;
    }

    private static Door relative(Jigsaw jigsaw, BlockPos pos, Direction front, boolean inFloor) {
        return new Door(jigsaw.pos().getX() - pos.getX(), jigsaw.pos().getY() - pos.getY(), jigsaw.pos().getZ() - pos.getZ(), front, inFloor);
    }

    private static boolean rigid(StructurePiece piece) {
        return piece instanceof PoolStructurePiece pool && pool.getPoolElement().getProjection() == StructurePool.Projection.RIGID
                && !LongbeardMine.isMineElement(pool.getPoolElement());
    }

    /** the top ground block (not water) */
    public static int groundTop(Structure.Context context, int x, int z) {
        return context.chunkGenerator().getHeight(x, z, Heightmap.Type.OCEAN_FLOOR_WG, context.world(), context.noiseConfig()) - 1;
    }

    /** a building: rigid pieces that touch, and whether one of them joins a terrain-following piece */
    public static final class Building {
        final List<PoolStructurePiece> pieces = new ArrayList<>();
        boolean onStreet;

        public List<PoolStructurePiece> pieces() {
            return pieces;
        }

        public boolean onStreet() {
            return onStreet;
        }
    }

    /**
     * Moves each building of a planned structure onto its ground. anchor names the start piece's ground anchor jigsaw
     * (empty for none). Returns false when an anchored start would have to move more than MAX_FREE_MOVE.
     */
    public static boolean settle(Structure.Context context, List<StructurePiece> pieces, String anchor) {
        if (!settleBuildings) return true;
        StructureTemplateManager manager = context.structureTemplateManager();
        IntBinaryOperator ground = (x, z) -> groundTop(context, x, z);
        PoolStructurePiece start = !anchor.isEmpty() && !pieces.isEmpty() && pieces.getFirst() instanceof PoolStructurePiece pool ? pool : null;
        for (Building building : buildings(pieces)) {
            int move;
            if (start != null && building.pieces.contains(start)) {
                int needed = frontOffset(ground, start, anchorDoor(start, manager, anchor), anchorGroundY(start, manager, anchor));
                if (needed != Integer.MIN_VALUE && Math.abs(needed) > MAX_FREE_MOVE) return false;
                move = needed == Integer.MIN_VALUE ? move(ground, building, manager) : needed;
            } else {
                move = doorMove(ground, building, manager);
            }
            if (move != 0) for (PoolStructurePiece piece : building.pieces) piece.translate(0, move, 0);
        }
        return true;
    }

    /** whether a door stands over a foundation, so the ground in front of it, not under the piece, sets the piece */
    public static boolean overFoundation(Door door) {
        return door.exists() && door.row() >= FOUNDATION_DOOR_ROW;
    }

    /**
     * the piece of a building set by its door (a door over a foundation onto its street, on a template with no json
     * row), or null: it goes by the median
     */
    @Nullable
    public static PoolStructurePiece dugIn(Building building, StructureTemplateManager manager) {
        for (PoolStructurePiece piece : building.pieces) {
            if (!pinned(piece) && overFoundation(streetDoor(piece, manager))) return piece;
        }
        return null;
    }

    private static int doorMove(IntBinaryOperator ground, Building building, StructureTemplateManager manager) {
        PoolStructurePiece piece = dugIn(building, manager);
        if (piece == null) return move(ground, building, manager);
        return cap(frontOffset(ground, piece, streetDoor(piece, manager), groundY(piece, manager)), building.onStreet);
    }

    /** how far the ground in front of a door lies over the given ground row: the median of FRONT_CELLS cells; MIN_VALUE for no door */
    public static int frontOffset(IntBinaryOperator groundTop, PoolStructurePiece piece, Door door, int groundY) {
        if (!door.exists()) return Integer.MIN_VALUE;
        BlockPos pos = piece.getPos();
        return frontOffset(groundTop, pos.getX() + door.dx(), pos.getZ() + door.dz(), door.front(), groundY);
    }

    /** frontOffset from a door cell in world space */
    public static int frontOffset(IntBinaryOperator groundTop, int doorX, int doorZ, Direction front, int groundY) {
        int[] offsets = new int[FRONT_CELLS];
        for (int step = 1; step <= FRONT_CELLS; step++) {
            offsets[step - 1] = groundTop.applyAsInt(doorX + front.getOffsetX() * step, doorZ + front.getOffsetZ() * step) - groundY;
        }
        Arrays.sort(offsets);
        return offsets[FRONT_CELLS / 2];
    }

    /** how far a building should move to sit on its ground, already capped */
    public static int move(IntBinaryOperator ground, Building building, StructureTemplateManager manager) {
        return cap(medianOffset(ground, building, manager), building.onStreet);
    }

    /** a median offset (or MIN_VALUE) as the move it allows: none, or at most a door step on a street */
    public static int cap(int median, boolean onStreet) {
        int cap = onStreet ? MAX_DOOR_STEP : MAX_FREE_MOVE;
        return median == Integer.MIN_VALUE ? 0 : MathHelper.clamp(median, -cap, cap);
    }

    /**
     * the median height of the ground over the building's ground row, counting only the pieces that sit on the ground;
     * MIN_VALUE when none do (it stands raised on purpose, or is all underground)
     */
    public static int medianOffset(IntBinaryOperator groundTop, Building building, StructureTemplateManager manager) {
        List<BlockBox> boxes = new ArrayList<>(building.pieces.size());
        IntList groundYs = new IntArrayList(building.pieces.size());
        for (PoolStructurePiece piece : building.pieces) {
            boxes.add(piece.getBoundingBox());
            groundYs.add(groundY(piece, manager));
        }
        return medianOffset(groundTop, boxes, groundYs);
    }

    /** medianOffset for pieces given as their boxes and the world y of each one's ground row */
    public static int medianOffset(IntBinaryOperator groundTop, List<BlockBox> boxes, IntList groundYs) {
        int[] offsets = new int[64];
        int count = 0;
        for (int p = 0; p < boxes.size(); p++) {
            BlockBox box = boxes.get(p);
            int ground = groundYs.getInt(p);
            int raised = 0, buried = 0, seen = 0;
            int start = count;
            for (int x = box.getMinX(); x <= box.getMaxX(); x += SAMPLE_STEP) {
                for (int z = box.getMinZ(); z <= box.getMaxZ(); z += SAMPLE_STEP) {
                    int top = groundTop.applyAsInt(x, z);
                    int offset = top - ground;
                    if (offset < -RAISED) raised++;
                    if (top - box.getMaxY() > BURIED) buried++;
                    seen++;
                    if (count == offsets.length) offsets = Arrays.copyOf(offsets, count * 2);
                    offsets[count++] = offset;
                }
            }
            // a piece held well over the ground on purpose, or buried under it, isn't what sets the building down
            if (raised * 2 > seen || buried * 2 > seen) count = start;
        }
        if (count == 0) return Integer.MIN_VALUE;
        Arrays.sort(offsets, 0, count);
        return offsets[count / 2];
    }

    /** groups the rigid pieces into buildings: pieces whose boxes touch belong together */
    public static List<Building> buildings(List<StructurePiece> pieces) {
        List<PoolStructurePiece> rigid = new ArrayList<>();
        List<BlockBox> following = new ArrayList<>();
        for (StructurePiece piece : pieces) {
            if (rigid(piece)) rigid.add((PoolStructurePiece) piece);
            else if (piece instanceof PoolStructurePiece pool && pool.getPoolElement().getProjection() == StructurePool.Projection.TERRAIN_MATCHING)
                following.add(piece.getBoundingBox());
        }
        int[] parent = new int[rigid.size()];
        for (int i = 0; i < parent.length; i++) parent[i] = i;
        for (int i = 0; i < rigid.size(); i++) {
            BlockBox a = rigid.get(i).getBoundingBox().expand(1);
            for (int j = i + 1; j < rigid.size(); j++) {
                if (a.intersects(rigid.get(j).getBoundingBox())) union(parent, i, j);
            }
        }
        Map<Integer, Building> byRoot = new HashMap<>();
        for (int i = 0; i < rigid.size(); i++) {
            PoolStructurePiece piece = rigid.get(i);
            Building building = byRoot.computeIfAbsent(find(parent, i), root -> new Building());
            building.pieces.add(piece);
            if (!building.onStreet && joinsStreet(piece, following)) building.onStreet = true;
        }
        return new ArrayList<>(byRoot.values());
    }

    private static boolean joinsStreet(PoolStructurePiece piece, List<BlockBox> following) {
        for (JigsawJunction junction : piece.getJunctions()) {
            if (junction.getDestProjection() == StructurePool.Projection.TERRAIN_MATCHING) return true;
        }
        BlockBox grown = piece.getBoundingBox().expand(1);
        for (BlockBox street : following) {
            if (grown.getMinX() <= street.getMaxX() && grown.getMaxX() >= street.getMinX()
                    && grown.getMinZ() <= street.getMaxZ() && grown.getMaxZ() >= street.getMinZ()) return true;
        }
        return false;
    }

    private static int find(int[] parent, int i) {
        while (parent[i] != i) {
            parent[i] = parent[parent[i]];
            i = parent[i];
        }
        return i;
    }

    private static void union(int[] parent, int a, int b) {
        parent[find(parent, a)] = find(parent, b);
    }
}
