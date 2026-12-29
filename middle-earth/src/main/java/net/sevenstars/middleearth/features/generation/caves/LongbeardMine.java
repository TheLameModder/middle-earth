package net.sevenstars.middleearth.features.generation.caves;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.block.Blocks;
import net.minecraft.registry.Registries;
import net.minecraft.state.property.Properties;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.structure.PoolStructurePiece;
import net.minecraft.structure.StructureLiquidSettings;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructurePlacementData;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.structure.StructureTemplateManager;
import net.minecraft.structure.pool.SinglePoolElement;
import net.minecraft.structure.pool.StructurePool;
import net.minecraft.structure.pool.StructurePoolElement;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.gen.structure.Structure;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.generation.chunkgen.CaveProbe;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.UnaryOperator;

/**
 * The mines under the Longbeard fortresses. A Hall, Hold or Deep is assembled as usual; every jigsaw of it that asks for
 * the pool longbeards/mine/start (the plug at the bottom of a mine entrance room's floor hole) gets a laddered shaft down
 * to a hub, and one mine grows from all the hubs together with Lex's dwarf mine pieces, worked and lit rather than aged.
 * Bigger fortresses get bigger, deeper mines. Where entrances end up in separate parts of the mine, a hewn passage with
 * stairs joins them, so a fortress has one mine however many ways lead into it. The growth is MineGrower's; a fortress's
 * mine (its size, levels, reach and layout) is read from its structure JSON by MineData.
 */
public final class LongbeardMine {
    /** A fortress's mine: grown to minPieces up to maxPieces, over levels levels, within reach blocks of the nearest hub. */
    public record Tier(int minPieces, int maxPieces, int levels, int reach, MineLayout layout, Hub hub) {
        private static final int MAX_PIECES = 1024;
        private static final int MAX_LEVELS = 8;
        private static final int MAX_REACH = 128;
        private static final int MAX_DEPTH = 64;

        // before CODEC, so the class initialises it first
        private static final Codec<Hub> HUB = RecordCodecBuilder.<Hub>create(instance -> instance.group(
                Codec.intRange(1, MAX_DEPTH).fieldOf("shaft_depth").forGetter(Hub::shaftDepth),
                Codec.intRange(1, 16).fieldOf("tries").forGetter(Hub::tries),
                Codec.intRange(0, MAX_DEPTH).fieldOf("step").forGetter(Hub::step),
                Codec.intRange(0, 16).fieldOf("half").forGetter(Hub::half),
                Codec.intRange(1, MAX_DEPTH).fieldOf("level_drop").forGetter(Hub::levelDrop),
                Codec.intRange(0, MAX_DEPTH).fieldOf("level_slack").forGetter(Hub::levelSlack),
                Codec.intRange(1, 256).fieldOf("connect_tries").forGetter(Hub::connectTries),
                Codec.intRange(1, 16).fieldOf("lead").forGetter(Hub::lead),
                Codec.INT.fieldOf("salt").forGetter(Hub::salt)
        ).apply(instance, Hub::new));

        public static final Codec<Tier> CODEC = RecordCodecBuilder.<Tier>create(instance -> instance.group(
                Codec.intRange(1, MAX_PIECES).fieldOf("min_pieces").forGetter(Tier::minPieces),
                Codec.intRange(1, MAX_PIECES).fieldOf("max_pieces").forGetter(Tier::maxPieces),
                Codec.intRange(1, MAX_LEVELS).fieldOf("levels").forGetter(Tier::levels),
                Codec.intRange(1, MAX_REACH).fieldOf("reach").forGetter(Tier::reach),
                MineLayout.CODEC.fieldOf("layout").forGetter(Tier::layout),
                HUB.fieldOf("hub").forGetter(Tier::hub)
        ).apply(instance, Tier::new)).validate(tier -> tier.maxPieces() >= tier.minPieces() ? DataResult.success(tier)
                : DataResult.error(() -> "max_pieces below min_pieces: " + tier));
    }

    /**
     * Where a fortress's mine meets it, and how its entrances are joined. Each hub's origin is shaftDepth under its plug, tried
     * tries times, step deeper each time, while it would cut the fortress or another hub; half is its half-width either side
     * of the plug. A level takes the mine about levelDrop down, with levelSlack spare below the last. Cut-off parts try their
     * connectTries closest pairs of open ends, each passage running lead straight cells out of and into its openings.
     */
    public record Hub(int shaftDepth, int tries, int step, int half, int levelDrop, int levelSlack, int connectTries, int lead, int salt) {
    }

    private static final Identifier PLUG_POOL = MiddleEarth.id("longbeards/mine/start");
    private static final String MISTY = "misty/dwarf_mine/";
    private static final String OURS = "longbeards/mine/";
    private static final Identifier MINE_CORRIDOR = MiddleEarth.id("mine_corridor");
    private static final Identifier LADDER = MiddleEarth.id("spruce_ladder");

    private record Plug(BlockPos pos, PoolStructurePiece room) {
    }

    private final Structure.Context context;
    private final Tier tier;
    private final StructureTemplateManager manager;
    private final Registry<StructurePool> pools;
    private final UnaryOperator<RegistryKey<StructurePool>> poolMap;
    private final List<BlockBox> fortress = new ArrayList<>();
    private final List<BlockPos> hubCentres = new ArrayList<>();
    private final MineSession session;
    private MineGrower grower;
    private int topY = Integer.MIN_VALUE;
    private int bottomY = Integer.MAX_VALUE;
    private int roots;

    private LongbeardMine(Structure.Context context, Tier tier, List<StructurePiece> structure) {
        this.context = context;
        this.tier = tier;
        this.manager = context.structureTemplateManager();
        this.pools = context.dynamicRegistryManager().getOrThrow(RegistryKeys.TEMPLATE_POOL);
        this.poolMap = poolMap(tier);
        for (StructurePiece piece : structure) fortress.add(piece.getBoundingBox());
        this.session = new MineSession(context, new CaveProbe(context.seed(), context.world()), this::outOfBounds);
    }

    /** The tier of a Longbeard fortress, or null for any other structure. */
    public static Tier tierOf(Structure.Context context, Structure structure) {
        Identifier id = context.dynamicRegistryManager().getOrThrow(RegistryKeys.STRUCTURE).getId(structure);
        return id == null ? null : MineData.tier(id);
    }

    /** A piece of a mine: kept out of the fortress's terrain adaptation, which would carve the rock around it. */
    public static boolean isMineElement(StructurePoolElement element) {
        return element instanceof SinglePoolElement single && single.location.left().map(id -> id.getPath().startsWith(MISTY)).orElse(false);
    }

    /** The mine pieces for the fortress assembled from these pieces, in the order they are to be placed (after the fortress's). */
    public static List<StructurePiece> grow(Structure.Context context, Tier tier, List<StructurePiece> structure) {
        return new LongbeardMine(context, tier, structure).build(structure);
    }

    // a mine's pieces name Lex's pools; they draw from our copies, and a one-level mine swaps its level and stair exits for corridors
    private static UnaryOperator<RegistryKey<StructurePool>> poolMap(Tier tier) {
        return key -> {
            Identifier id = key.getValue();
            if (!id.getNamespace().equals(MiddleEarth.MOD_ID) || !id.getPath().startsWith(MISTY)) return key;
            String name = id.getPath().substring(MISTY.length());
            if (tier.levels() == 1 && (name.equals("levels") || name.equals("stairs"))) name = "corridors";
            return RegistryKey.of(RegistryKeys.TEMPLATE_POOL, MiddleEarth.id(OURS + name));
        };
    }

    private RegistryEntry<StructurePool> pool(String name) {
        return pools.getOrThrow(RegistryKey.of(RegistryKeys.TEMPLATE_POOL, MiddleEarth.id(OURS + name)));
    }

    private List<StructurePiece> build(List<StructurePiece> structure) {
        List<Plug> plugs = plugs(structure);
        if (plugs.isEmpty()) return List.of();
        List<StructurePiece> all = new ArrayList<>();
        List<StructurePiece> shafts = new ArrayList<>();
        for (Plug plug : plugs) {
            PoolStructurePiece hub = hub(plug, all);
            if (hub == null) continue;
            all.add(hub);
            BlockBox box = hub.getBoundingBox();
            hubCentres.add(new BlockPos(box.getCenter().getX(), box.getMinY() + 1, box.getCenter().getZ()));
            topY = Math.max(topY, box.getMaxY());
            bottomY = Math.min(bottomY, box.getMinY() - (tier.levels() - 1) * tier.hub().levelDrop() - tier.hub().levelSlack());
            shafts.add(shaft(plug, box.getMinY() + 1));
        }
        roots = all.size();
        if (roots == 0) return List.of();

        grower = new MineGrower(session, tier.layout(), new Growth(), all, roots, hubCentres);
        BlockPos first = hubCentres.getFirst();
        grower.grow(first.getX(), first.getZ(), tier.minPieces(), tier.maxPieces());
        grower.joinNearbyEnds();
        if (roots > 1) connect(all);
        grower.sealLevels();
        grower.capOpenings();

        List<StructurePiece> result = new ArrayList<>(all);
        result.addAll(shafts);
        return result;
    }

    // every jigsaw of the fortress that asks for the mine, in a fixed order
    private List<Plug> plugs(List<StructurePiece> structure) {
        List<Plug> plugs = new ArrayList<>();
        for (StructurePiece piece : structure) {
            if (!(piece instanceof PoolStructurePiece room)) continue;
            for (StructureTemplate.JigsawBlockInfo jigsaw : room.getPoolElement().getStructureBlockInfos(manager, room.getPos(), room.getRotation(), Random.create(0))) {
                if (PLUG_POOL.equals(jigsaw.pool().getValue())) plugs.add(new Plug(jigsaw.info().pos(), room));
            }
        }
        plugs.sort(Comparator.comparingLong(plug -> plug.pos().asLong()));
        return plugs;
    }

    // the hub under a plug, centred on it, lower down when it would cut into the fortress or another hub
    private PoolStructurePiece hub(Plug plug, List<StructurePiece> hubs) {
        StructurePoolElement element = pool("hub").value().getRandomElement(MineGrower.random(context.seed(), plug.pos(), tier.layout().salts().random() + tier.hub().salt()));
        for (int t = 0; t < tier.hub().tries(); t++) {
            BlockPos origin = new BlockPos(plug.pos().getX() - tier.hub().half(), plug.pos().getY() - tier.hub().shaftDepth() - t * tier.hub().step(), plug.pos().getZ() - tier.hub().half());
            BlockBox box = element.getBoundingBox(manager, origin, BlockRotation.NONE);
            if (MineGrower.overlaps(box, fortress) || MineGrower.overlaps(box, MineGrower.boxesOf(hubs))) continue;
            return new PoolStructurePiece(manager, element, origin, element.getGroundLevelDelta(), BlockRotation.NONE, box, StructureLiquidSettings.APPLY_WATERLOGGING);
        }
        return null;
    }

    // the shaft from the plug to the hub floor: straight down under the room's floor hole, carrying on the room's ladder
    private MineShaftPiece shaft(Plug plug, int footY) {
        BlockPos ladder = plug.pos().up();
        Direction facing = Direction.NORTH;
        List<Long> hole = new ArrayList<>();
        if (plug.room().getPoolElement() instanceof SinglePoolElement single && single.location.left().isPresent()) {
            StructureTemplate template = manager.getTemplateOrBlank(single.location.left().get());
            StructurePlacementData placement = new StructurePlacementData().setRotation(plug.room().getRotation());
            for (StructureTemplate.StructureBlockInfo info : template.getInfosForBlock(plug.room().getPos(), placement, Blocks.AIR)) {
                if (info.pos().getY() == plug.pos().getY() + 1 && near(info.pos(), plug.pos())) hole.add(BlockPos.asLong(info.pos().getX(), 0, info.pos().getZ()));
            }
            StructureTemplate.StructureBlockInfo lowest = null;
            for (Identifier id : List.of(LADDER, Registries.BLOCK.getId(Blocks.LADDER))) {
                for (StructureTemplate.StructureBlockInfo info : template.getInfosForBlock(plug.room().getPos(), placement, Registries.BLOCK.get(id))) {
                    if (!near(info.pos(), plug.pos())) continue;
                    if (lowest == null || info.pos().getY() < lowest.pos().getY()) lowest = info;
                }
            }
            if (lowest != null) {
                ladder = lowest.pos();
                facing = lowest.state().rotate(plug.room().getRotation()).get(Properties.HORIZONTAL_FACING);
            }
        }
        // the hole always spans the plug and the ladder, whatever the template saved as air there
        for (int x = Math.min(plug.pos().getX(), ladder.getX()); x <= Math.max(plug.pos().getX(), ladder.getX()); x++) {
            for (int z = Math.min(plug.pos().getZ(), ladder.getZ()); z <= Math.max(plug.pos().getZ(), ladder.getZ()); z++) {
                long column = BlockPos.asLong(x, 0, z);
                if (!hole.contains(column)) hole.add(column);
            }
        }
        return new MineShaftPiece(plug.pos(), footY, hole.stream().mapToLong(Long::longValue).toArray(), ladder, facing, LADDER); // every mine ladder is the entrance's spruce one
    }

    private static boolean near(BlockPos pos, BlockPos plug) {
        return Math.abs(pos.getX() - plug.getX()) <= 2 && Math.abs(pos.getZ() - plug.getZ()) <= 2;
    }

    // between the hubs' tops and as many levels under them as the tier has, near a hub, clear of the fortress
    private boolean outOfBounds(BlockBox box) {
        if (box.getMaxY() > topY || box.getMinY() < bottomY) return true;
        int x = (box.getMinX() + box.getMaxX()) / 2;
        int z = (box.getMinZ() + box.getMaxZ()) / 2;
        long reach = (long) tier.reach() * tier.reach();
        for (BlockPos hub : hubCentres) {
            long dx = x - hub.getX();
            long dz = z - hub.getZ();
            if (dx * dx + dz * dz <= reach) return false;
        }
        return true;
    }

    // every hub's part of the mine joined to the first hub's: the closest pair of open ends that a stepped passage can join
    private void connect(List<StructurePiece> all) {
        for (int pass = 0; pass < roots; pass++) {
            int[] part = parts(all);
            int apart = -1;
            for (int r = 1; r < roots; r++) {
                if (part[r] != part[0]) {
                    apart = r;
                    break;
                }
            }
            if (apart < 0) return;
            MineOpenings openings = new MineOpenings(session, all);
            List<Integer> main = new ArrayList<>();
            List<Integer> cut = new ArrayList<>();
            for (int i = 0; i < openings.size(); i++) {
                if (openings.facings.get(i).getAxis() == Direction.Axis.Y || openings.connected(i) || grower.joined.contains(openings.positions.get(i))) continue;
                int owner = part[openings.owners.get(i)];
                if (owner == part[0]) main.add(i);
                else if (owner == part[apart]) cut.add(i);
            }
            List<int[]> pairs = new ArrayList<>();
            for (int a : cut) {
                for (int b : main) pairs.add(new int[]{a, b, (int) Math.min(Integer.MAX_VALUE, openings.positions.get(a).getManhattanDistance(openings.positions.get(b)))});
            }
            pairs.sort(Comparator.comparingInt(pair -> pair[2]));
            boolean done = false;
            for (int n = 0; n < Math.min(tier.hub().connectTries(), pairs.size()) && !done; n++) {
                int a = pairs.get(n)[0];
                int b = pairs.get(n)[1];
                List<int[]> path = route(openings.positions.get(a), openings.facings.get(a), openings.positions.get(b), openings.facings.get(b));
                if (path == null) continue;
                MineConnectorPiece connector = new MineConnectorPiece(path);
                grower.link(all.get(openings.owners.get(a)), all.get(openings.owners.get(b)), connector);
                all.add(connector);
                grower.joined.add(openings.positions.get(a));
                grower.joined.add(openings.positions.get(b));
                done = true;
            }
            if (!done) return; // this entrance keeps its own mine
        }
    }

    // which part of the mine each piece belongs to, numbered by the first piece reached in it
    private int[] parts(List<StructurePiece> all) {
        int[] part = new int[all.size()];
        Arrays.fill(part, -1);
        Map<StructurePiece, Integer> indices = grower.indices();
        MineOpenings openings = new MineOpenings(session, all);
        Map<BlockPos, Integer> at = MineGrower.ownersAt(openings);
        for (int start = 0; start < all.size(); start++) {
            if (part[start] >= 0) continue;
            Deque<Integer> queue = new ArrayDeque<>();
            queue.add(start);
            part[start] = start;
            while (!queue.isEmpty()) {
                int index = queue.poll();
                for (int next : grower.neighbours(indices, openings, at, index)) {
                    if (part[next] >= 0) continue;
                    part[next] = start;
                    queue.add(next);
                }
            }
        }
        return part;
    }

    // Cells of a passage from one opening to another: straight out of the first, along one axis and then the other, straight
    // into the second. The floor climbs or drops a block per cell on the straight runs, never on a turn. Null when the
    // runs are too short for the height between them, or the passage would cut the fortress or leave the mine's bounds.
    private List<int[]> route(BlockPos from, Direction fromFacing, BlockPos to, Direction toFacing) {
        List<BlockPos> line = new ArrayList<>();
        BlockPos start = from.offset(fromFacing);
        BlockPos end = to.offset(toFacing);
        for (int i = 0; i < tier.hub().lead(); i++) line.add(start.offset(fromFacing, i));
        BlockPos turnFrom = line.getLast();
        BlockPos turnTo = end.offset(toFacing, tier.hub().lead() - 1);
        BlockPos cursor = turnFrom;
        boolean xFirst = fromFacing.getAxis() == Direction.Axis.X;
        for (int leg = 0; leg < 2; leg++) {
            boolean alongX = (leg == 0) == xFirst;
            int goal = alongX ? turnTo.getX() : turnTo.getZ();
            while ((alongX ? cursor.getX() : cursor.getZ()) != goal) {
                int now = alongX ? cursor.getX() : cursor.getZ();
                cursor = alongX ? cursor.add(Integer.signum(goal - now), 0, 0) : cursor.add(0, 0, Integer.signum(goal - now));
                line.add(cursor);
            }
        }
        for (int i = tier.hub().lead() - 2; i >= 0; i--) line.add(end.offset(toFacing, i));
        if (line.size() > tier.reach() * 2) return null;

        int floor = from.getY() - 1;
        int goalFloor = to.getY() - 1;
        List<int[]> path = new ArrayList<>();
        for (int i = 0; i < line.size(); i++) {
            BlockPos cell = line.get(i);
            int facing = -1;
            boolean straight = i >= tier.hub().lead() && i < line.size() - tier.hub().lead() && i > 0 && i + 1 < line.size()
                    && sameStep(line.get(i - 1), cell, line.get(i + 1));
            if (straight && floor != goalFloor) {
                Direction move = Direction.fromVector(cell.getX() - line.get(i - 1).getX(), 0, cell.getZ() - line.get(i - 1).getZ(), null);
                if (move == null) return null;
                if (goalFloor > floor) {
                    floor++;
                    facing = move.getHorizontalQuarterTurns();
                    path.add(new int[]{cell.getX(), floor, cell.getZ(), facing});
                } else {
                    path.add(new int[]{cell.getX(), floor, cell.getZ(), move.getOpposite().getHorizontalQuarterTurns()});
                    floor--;
                }
                continue;
            }
            path.add(new int[]{cell.getX(), floor, cell.getZ(), facing});
        }
        if (floor != goalFloor) return null;
        for (int[] cell : path) {
            BlockBox box = new BlockBox(cell[0] - 1, cell[1], cell[2] - 1, cell[0] + 1, cell[1] + 4, cell[2] + 1);
            if (MineGrower.overlaps(box, fortress) || session.outOfBounds(box)) return null;
        }
        return path;
    }

    private static boolean sameStep(BlockPos before, BlockPos cell, BlockPos after) {
        return cell.getX() - before.getX() == after.getX() - cell.getX() && cell.getZ() - before.getZ() == after.getZ() - cell.getZ();
    }

    // the Longbeard side of the growth: our copies of the pools, the dwarf mine's jigsaws mapped onto them, and every
    // layout kept clear of the fortress
    private final class Growth implements MineGrower.Hooks {
        @Override
        public List<StructurePiece> assemble(MineGrower.Pool pool, BlockPos start, Direction facing, int size, int limit, List<BlockBox> taken,
                                             JigsawAssembler.Fit accept, JigsawAssembler.Fit acceptEnd, Random random) {
            String name = switch (pool) {
                case CORRIDORS -> "corridors";
                case ENDS -> "ends";
                case PLUGS -> "plugs";
            };
            List<BlockBox> blocked = new ArrayList<>(fortress);
            blocked.addAll(taken);
            return JigsawAssembler.assemble(context, pool(name), Optional.of(MINE_CORRIDOR), Optional.of(facing), start, size, limit, blocked, accept, acceptEnd, random, poolMap);
        }
    }
}
