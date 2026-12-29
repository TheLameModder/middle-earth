package net.sevenstars.middleearth.features.generation.ruins;

import net.minecraft.block.JigsawBlock;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.structure.PoolStructurePiece;
import net.minecraft.structure.StructureLiquidSettings;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.structure.StructureTemplateManager;
import net.minecraft.structure.pool.EmptyPoolElement;
import net.minecraft.structure.pool.StructurePool;
import net.minecraft.structure.pool.StructurePoolElement;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.HeightLimitView;
import net.minecraft.world.gen.structure.Structure;
import net.sevenstars.middleearth.MiddleEarth;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;

// Lays out the Himring fortress from its jigsaw templates, by the rules the structure's JSON sets (HimringLayout), where plain jigsaw growth can't promise
// what the ruin needs. The core (walls, keep, gatehouses, well) is centred on the crown; each building plot of the core
// takes a different outbuilding; the keep's stair and the well shaft drop to the first level. Each of the three levels
// then grows rooms and corridors out from its entrances, and must also place its way on: the stairwell to the level
// below, or on the last level the vault, as far from where the level was entered as it fits. Doors left open are
// joined to a door that meets them, or capped with rubble. A level that can't place its way on is laid again. Last,
// where a piece of the second-last level lies over one of the last, its floor may rot through into the water (HimringBreakthroughPiece)
final class HimringAssembler {
    private static final StructureLiquidSettings LIQUIDS = StructureLiquidSettings.IGNORE_WATERLOGGING;

    private record Variant(List<StructureTemplate.JigsawBlockInfo> jigsaws, BlockBox box) {
    }

    private record Open(PoolStructurePiece piece, StructureTemplate.JigsawBlockInfo jigsaw) {
        BlockPos pos() {
            return jigsaw.info().pos();
        }

        Direction facing() {
            return JigsawBlock.getFacing(jigsaw.info().state());
        }
    }

    private final StructureTemplateManager manager;
    private final Registry<StructurePool> pools;
    private final HeightLimitView heights;
    private final Random random;
    private final BlockPos center;
    private final HimringLayout layout;
    private final MoundGround ground;
    private final List<BlockBox> boxes = new ArrayList<>();
    private final Map<StructurePoolElement, Variant[]> variants = new IdentityHashMap<>();
    private final List<List<PoolStructurePiece>> byLevel = new ArrayList<>();

    private HimringAssembler(Structure.Context context, Random random, BlockPos center, HimringLayout layout, MoundGround ground) {
        this.manager = context.structureTemplateManager();
        this.pools = context.dynamicRegistryManager().getOrThrow(RegistryKeys.TEMPLATE_POOL);
        this.heights = context.world();
        this.random = random;
        this.center = center;
        this.layout = layout;
        this.ground = ground;
    }

    // the pieces, the core first; empty when the core's template is missing
    static List<StructurePiece> assemble(Structure.Context context, Random random, BlockPos center, BlockRotation rotation, HimringLayout layout, MoundGround ground) {
        return new HimringAssembler(context, random, center, layout, ground).run(rotation);
    }

    private List<StructurePiece> run(BlockRotation rotation) {
        List<StructurePiece> pieces = new ArrayList<>();
        PoolStructurePiece core = core(rotation);
        if (core == null) return pieces;
        pieces.add(core);
        List<Open> entrances = new ArrayList<>();
        List<Open> plots = new ArrayList<>();
        for (StructureTemplate.JigsawBlockInfo jigsaw : jigsaws(core)) {
            if (jigsaw.pool().equals(layout.outbuildings())) plots.add(new Open(core, jigsaw));
            else if (JigsawBlock.getFacing(jigsaw.info().state()) == Direction.DOWN) entrances.add(new Open(core, jigsaw));
        }
        outbuildings(plots, pieces);
        // the keep's stair, then whatever its foot leads into; the well shaft first, so the levels are laid round it
        List<Open> seeds = new ArrayList<>();
        for (Open entrance : entrances) {
            PoolStructurePiece shaft = attach(entrance, entrance.jigsaw().pool(), box -> true, null);
            if (shaft == null) {
                MiddleEarth.LOGGER.logError("Himring: nothing fits under " + entrance.jigsaw().pool().getValue());
                continue;
            }
            pieces.add(shaft);
            for (Open door : doors(shaft, entrance)) seeds.addAll(lead(door, pieces));
        }
        for (HimringLayout.Level level : layout.levels()) {
            seeds = level(level, seeds, pieces);
            if (seeds.isEmpty()) break;
        }
        int levels = layout.levels().size();
        if (levels >= 2 && byLevel.size() == levels) breakthroughs(byLevel.get(levels - 2), byLevel.get(levels - 1), pieces);
        return pieces;
    }

    private PoolStructurePiece core(BlockRotation rotation) {
        Optional<RegistryEntry.Reference<StructurePool>> pool = pools.getOptional(layout.core());
        if (pool.isEmpty()) return null;
        StructurePoolElement element = pool.get().value().getRandomElement(random);
        if (element == EmptyPoolElement.INSTANCE) return null;
        Variant variant = variant(element, rotation);
        for (StructureTemplate.JigsawBlockInfo jigsaw : variant.jigsaws()) {
            if (!layout.center().equals(jigsaw.name())) continue;
            BlockPos origin = center.subtract(jigsaw.info().pos());
            return piece(element, origin, rotation, variant.box().offset(origin.getX(), origin.getY(), origin.getZ()));
        }
        MiddleEarth.LOGGER.logError("Himring core template has no centre jigsaw");
        return null;
    }

    // each plot takes the first outbuilding (in random order) not used yet that fits it
    private void outbuildings(List<Open> plots, List<StructurePiece> pieces) {
        Optional<RegistryEntry.Reference<StructurePool>> pool = pools.getOptional(layout.outbuildings());
        if (pool.isEmpty()) return;
        List<StructurePoolElement> unused = new ArrayList<>(new LinkedHashSet<>(pool.get().value().getElementIndicesInRandomOrder(random)));
        List<BlockBox> buildings = new ArrayList<>();
        for (Open plot : shuffled(plots)) {
            for (StructurePoolElement element : unused) {
                PoolStructurePiece building = fitTo(plot, element, box -> buildings.stream().noneMatch(box::intersects));
                if (building == null) continue;
                buildings.add(building.getBoundingBox());
                pieces.add(building);
                unused.remove(element);
                break;
            }
        }
    }

    // a seed door's own pool, when it isn't a level's, is a room that must come first (the cistern under the well)
    private List<Open> lead(Open door, List<StructurePiece> pieces) {
        boolean levelPool = layout.levels().stream().anyMatch(level -> level.rooms().equals(door.jigsaw().pool()) || level.corridors().equals(door.jigsaw().pool()));
        if (levelPool) return List.of(door);
        PoolStructurePiece first = attach(door, door.jigsaw().pool(), box -> fitsLevel(box, layout.levels().get(0)), null);
        if (first == null) return List.of();
        pieces.add(first);
        return doors(first, door);
    }

    // grows one level from its seed doors; returns the doors of the way on that lead down, empty when there is none
    private List<Open> level(HimringLayout.Level level, List<Open> seeds, List<StructurePiece> pieces) {
        for (int attempt = 0; attempt < layout.levelTries(); attempt++) {
            List<PoolStructurePiece> laid = new ArrayList<>();
            List<Open> open = new ArrayList<>(seeds);
            List<Open> dead = new ArrayList<>();
            Map<StructurePoolElement, Integer> used = new HashMap<>();
            int target = level.minRooms() + random.nextInt(level.maxRooms() - level.minRooms() + 1);
            int rooms = 0;
            while (!open.isEmpty() && rooms < target && laid.size() < layout.maxPieces()) {
                Open door = open.remove(random.nextInt(open.size()));
                boolean roomFirst = random.nextFloat() < layout.roomChance();
                PoolStructurePiece piece = null;
                for (int pick = 0; pick < 2 && piece == null; pick++) {
                    boolean room = roomFirst == (pick == 0);
                    piece = attach(door, room ? level.rooms() : level.corridors(), box -> fitsLevel(box, level), room ? used : null);
                    if (piece != null && room) rooms++;
                }
                if (piece == null) {
                    dead.add(door);
                    continue;
                }
                laid.add(piece);
                open.addAll(doors(piece, door));
            }
            open.addAll(dead);
            BlockPos entry = seeds.isEmpty() ? center : seeds.get(0).pos();
            PoolStructurePiece onward = null;
            Open taken = null;
            List<Open> far = new ArrayList<>(open);
            far.sort(Comparator.comparingDouble((Open o) -> -o.pos().getSquaredDistance(entry)));
            for (int i = 0; i < far.size() && onward == null; i++) {
                onward = attach(far.get(i), level.onward(), box -> fitsOnward(box, level), null);
                if (onward != null) taken = far.get(i);
            }
            if (onward == null && attempt < layout.levelTries() - 1) {
                for (PoolStructurePiece piece : laid) boxes.remove(piece.getBoundingBox());
                continue;
            }
            if (taken != null) {
                open.remove(taken);
                laid.add(onward);
            }
            close(open, laid);
            pieces.addAll(laid);
            byLevel.add(laid);
            if (onward == null) {
                MiddleEarth.LOGGER.logError("Himring: no way on from level " + (layout.levels().indexOf(level) + 1) + " after " + layout.levelTries() + " tries");
                return List.of();
            }
            int top = taken.pos().getY();
            List<Open> below = new ArrayList<>();
            for (Open door : doors(onward, taken)) if (door.pos().getY() < top) below.add(door);
            return below;
        }
        return List.of();
    }

    // a few pieces of the upper level over ones of the lower, chosen at random, each offered the chance to rot through
    private void breakthroughs(List<PoolStructurePiece> upper, List<PoolStructurePiece> lower, List<StructurePiece> pieces) {
        if (layout.breakthroughs() == 0) return;
        int made = 0;
        for (PoolStructurePiece top : shuffled(upper)) {
            BlockBox a = top.getBoundingBox();
            for (PoolStructurePiece bottom : shuffled(lower)) {
                BlockBox b = bottom.getBoundingBox();
                if (b.getMaxY() >= a.getMinY()) continue;
                int x0 = Math.max(a.getMinX(), b.getMinX()) + 1, x1 = Math.min(a.getMaxX(), b.getMaxX()) - 1;
                int z0 = Math.max(a.getMinZ(), b.getMinZ()) + 1, z1 = Math.min(a.getMaxZ(), b.getMaxZ()) - 1;
                if (x1 - x0 + 1 < layout.overlapMin() || z1 - z0 + 1 < layout.overlapMin()) continue;
                pieces.add(new HimringBreakthroughPiece(new BlockBox(x0, b.getMinY(), z0, x1, a.getMaxY(), z1), a.getMinY()));
                if (++made >= layout.breakthroughs()) return;
                break;
            }
        }
    }

    // open doors facing each other stay open; the rest get a rubble cap where one fits
    private void close(List<Open> open, List<PoolStructurePiece> laid) {
        List<Open> left = new ArrayList<>(open);
        for (Open door : open) {
            if (!left.contains(door)) continue;
            BlockPos front = door.pos().offset(door.facing());
            Open partner = left.stream().filter(o -> o != door && o.pos().equals(front) && o.facing() == door.facing().getOpposite()).findFirst().orElse(null);
            if (partner != null) {
                left.remove(door);
                left.remove(partner);
            }
        }
        for (Open door : left) {
            PoolStructurePiece cap = attach(door, layout.caps(), box -> true, null);
            if (cap != null) laid.add(cap);
        }
    }

    // the first element of the pool, in random weighted order, that attaches to door and passes test
    private PoolStructurePiece attach(Open door, RegistryKey<StructurePool> key, java.util.function.Predicate<BlockBox> test, Map<StructurePoolElement, Integer> used) {
        Optional<RegistryEntry.Reference<StructurePool>> pool = pools.getOptional(key);
        if (pool.isEmpty()) return null;
        for (StructurePoolElement element : new LinkedHashSet<>(pool.get().value().getElementIndicesInRandomOrder(random))) {
            if (element == EmptyPoolElement.INSTANCE) continue;
            if (used != null && used.getOrDefault(element, 0) >= layout.sameRoomMax()) continue;
            PoolStructurePiece piece = fitTo(door, element, test);
            if (piece == null) continue;
            if (used != null) used.merge(element, 1, Integer::sum);
            return piece;
        }
        return null;
    }

    private PoolStructurePiece fitTo(Open door, StructurePoolElement element, java.util.function.Predicate<BlockBox> test) {
        BlockPos front = door.pos().offset(door.facing());
        for (BlockRotation rotation : BlockRotation.randomRotationOrder(random)) {
            Variant variant = variant(element, rotation);
            for (StructureTemplate.JigsawBlockInfo other : variant.jigsaws()) {
                if (!JigsawBlock.attachmentMatches(door.jigsaw(), other)) continue;
                BlockPos origin = front.subtract(other.info().pos());
                BlockBox box = variant.box().offset(origin.getX(), origin.getY(), origin.getZ());
                if (boxes.stream().anyMatch(box::intersects) || !test.test(box)) continue;
                PoolStructurePiece piece = piece(element, origin, rotation, box);
                boxes.add(box);
                return piece;
            }
        }
        return null;
    }

    private boolean fitsLevel(BlockBox box, HimringLayout.Level level) {
        return within(box, level.radius()) && underground(box);
    }

    // the way on sets out from the level's outermost doors, so it may run a stairwell's length past the level's edge
    private boolean fitsOnward(BlockBox box, HimringLayout.Level level) {
        return within(box, level.radius() + layout.onwardReach()) && box.getMinY() > heights.getBottomY() + 4 && underground(box);
    }

    private boolean within(BlockBox box, int radius) {
        return Math.max(Math.max(Math.abs(box.getMinX() - center.getX()), Math.abs(box.getMaxX() - center.getX())),
                Math.max(Math.abs(box.getMinZ() - center.getZ()), Math.abs(box.getMaxZ() - center.getZ()))) <= radius;
    }

    // out past the walls the hill falls away, so the rock over a piece is checked at its corners and middle
    private boolean underground(BlockBox box) {
        if (box.getMinY() <= heights.getBottomY() + 2) return false;
        int[][] spots = {{box.getMinX(), box.getMinZ()}, {box.getMaxX(), box.getMinZ()}, {box.getMinX(), box.getMaxZ()}, {box.getMaxX(), box.getMaxZ()},
                {box.getCenter().getX(), box.getCenter().getZ()}};
        for (int[] spot : spots) {
            if (ground.inWalls(spot[0] - center.getX(), spot[1] - center.getZ())) continue;
            if (RuinKit.terrainTop(spot[0], spot[1]) < box.getMaxY() + layout.wallClearance()) return false;
        }
        return true;
    }

    // the piece's door jigsaws, absolute, except the one it was attached by
    private List<Open> doors(PoolStructurePiece piece, Open by) {
        BlockPos joined = by.pos().offset(by.facing());
        List<Open> doors = new ArrayList<>();
        for (StructureTemplate.JigsawBlockInfo jigsaw : jigsaws(piece)) {
            if (!(layout.door().equals(jigsaw.name()) || layout.stairFoot().equals(jigsaw.name())) || jigsaw.info().pos().equals(joined)) continue;
            doors.add(new Open(piece, jigsaw));
        }
        return doors;
    }

    private List<StructureTemplate.JigsawBlockInfo> jigsaws(PoolStructurePiece piece) {
        return piece.getPoolElement().getStructureBlockInfos(manager, piece.getPos(), piece.getRotation(), random);
    }

    private Variant variant(StructurePoolElement element, BlockRotation rotation) {
        Variant[] all = variants.computeIfAbsent(element, key -> new Variant[BlockRotation.values().length]);
        Variant variant = all[rotation.ordinal()];
        if (variant == null) {
            variant = new Variant(element.getStructureBlockInfos(manager, BlockPos.ORIGIN, rotation, random), element.getBoundingBox(manager, BlockPos.ORIGIN, rotation));
            all[rotation.ordinal()] = variant;
        }
        return variant;
    }

    private PoolStructurePiece piece(StructurePoolElement element, BlockPos origin, BlockRotation rotation, BlockBox box) {
        return new PoolStructurePiece(manager, element, origin, element.getGroundLevelDelta(), rotation, box, LIQUIDS);
    }

    private <T> List<T> shuffled(List<T> list) {
        List<T> copy = new ArrayList<>(list);
        for (int i = copy.size() - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            T t = copy.get(i);
            copy.set(i, copy.get(j));
            copy.set(j, t);
        }
        return copy;
    }
}
