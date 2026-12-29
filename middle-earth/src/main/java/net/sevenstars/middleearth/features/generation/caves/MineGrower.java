package net.sevenstars.middleearth.features.generation.caves;

import net.minecraft.structure.StructurePiece;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.CheckedRandom;
import net.minecraft.util.math.random.ChunkRandom;
import net.minecraft.util.math.random.Random;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The growth both dwarf mines share. A mine starts from its root pieces (the first room of a Misty mine, the hubs of a
 * Longbeard one). Waves of corridor layouts grow from the open ends farthest from the centres; ends facing each other
 * across a little rock are joined; a level piece whose ladder or stair leads nowhere gets something attached or goes;
 * ends facing rock are capped with a dead end or a plug. The caller runs these stages in its own order, with its own
 * steps between them. What differs between the mines comes in through Hooks, every number from a MineLayout.
 */
final class MineGrower {
    static final int TUNNEL_HEIGHT = 3;
    private static final int MASK_8 = 0xFF;
    private static final int MASK_16 = 0xFFFF;

    /** The pools a mine draws from while it grows. */
    enum Pool { CORRIDORS, ENDS, PLUGS }

    interface Hooks {
        /** a layout from the pool, its first piece placed at start with its corridor jigsaw facing back */
        List<StructurePiece> assemble(Pool pool, BlockPos start, Direction facing, int size, int limit, List<BlockBox> taken,
                                      JigsawAssembler.Fit accept, JigsawAssembler.Fit acceptEnd, Random random);

        /** pieces added at an open end no layout fits from, 0 when the mine has nothing else to try there */
        default int whereBlocked(MineGrower grower, BlockPos opening, Direction out, List<BlockBox> taken) {
            return 0;
        }

        /** pieces added from the open ends over a drop, once a wave's layouts are in */
        default int overDrops(MineGrower grower, MineOpenings openings, List<Integer> drops, List<BlockBox> taken) {
            return 0;
        }

        /** the size a wave's growth is measured against the target by, given the pieces so far and this wave's */
        default int grownSize(int pieces, int addedThisWave) {
            return pieces;
        }
    }

    final MineSession session;
    final List<StructurePiece> pieces;
    // openings joined to another by a tunnel or passage, and openings a bridge leads across a drop from
    final Set<BlockPos> joined = new HashSet<>();
    final Set<BlockPos> bridged = new HashSet<>();
    private final MineLayout layout;
    private final Hooks hooks;
    private final int roots;
    private final List<BlockPos> centres;

    /** pieces holds the roots first; centres are where growth stretches away from */
    MineGrower(MineSession session, MineLayout layout, Hooks hooks, List<StructurePiece> pieces, int roots, List<BlockPos> centres) {
        this.session = session;
        this.layout = layout;
        this.hooks = hooks;
        this.pieces = pieces;
        this.roots = roots;
        this.centres = List.copyOf(centres);
    }

    static ChunkRandom random(long seed, BlockPos pos, int salt) {
        ChunkRandom random = new ChunkRandom(new CheckedRandom(0L));
        random.setRegionSeed(seed, pos.getX(), pos.getZ(), salt);
        return random;
    }

    // a random source of this mine, the layout's random salt added to the given one
    ChunkRandom random(BlockPos pos, int salt) {
        return random(session.context.seed(), pos, layout.salts().random() + salt);
    }

    // waves from the open ends, the farthest from every centre first, so the mine stretches outwards; the piece target
    // is drawn from the seed position. Every layout may not touch anything already there
    void grow(int seedX, int seedZ, int targetMin, int targetMax) {
        MineLayout.Waves waves = layout.waves();
        MineLayout.Salts salts = layout.salts();
        int target = targetMin + (MistyCaves.mix(seedX, seedZ, salts.target()) & MASK_16) % (targetMax - targetMin + 1);
        List<BlockBox> taken = boxesOf(pieces);
        int empty = 0;
        for (int wave = 0; wave < waves.max() && pieces.size() < target && empty < waves.maxEmpty(); wave++) {
            MineOpenings openings = new MineOpenings(session, pieces);
            List<Integer> open = new ArrayList<>();
            List<Integer> drops = new ArrayList<>();
            sortOpenings(openings, open, drops);
            sortFarthestFirst(open, openings, wave);
            int starts = waves.startsMin() + (MistyCaves.mix(seedX, seedZ, salts.waveStarts() + wave) & MASK_8) % waves.startsSpread();
            int added = 0;
            for (int n = 0; n < Math.min(starts, open.size()) && hooks.grownSize(pieces.size(), added) < target; n++) {
                int index = open.get(n);
                BlockPos opening = openings.positions.get(index);
                Direction out = openings.facings.get(index);
                Optional<List<StructurePiece>> grown = layoutFrom(opening, out, wave, target - hooks.grownSize(pieces.size(), added), taken, session::fits);
                if (grown.isEmpty()) {
                    added += hooks.whereBlocked(this, opening, out, taken);
                    continue;
                }
                addAll(taken, grown.get());
                added += grown.get().size();
            }
            added += hooks.overDrops(this, openings, drops, taken);
            empty = added == 0 ? empty + 1 : 0;
        }
    }

    // open ends going sideways with rock under the cell in front; the rest, unless bridged already, are over a drop
    private void sortOpenings(MineOpenings openings, List<Integer> open, List<Integer> drops) {
        for (int i = 0; i < openings.size(); i++) {
            Direction out = openings.facings.get(i);
            if (out.getAxis() == Direction.Axis.Y || openings.connected(i)) continue;
            BlockPos front = openings.positions.get(i).offset(out);
            if (session.probe.solid(front.getX(), front.getY() - 1, front.getZ())) {
                open.add(i);
            } else if (!bridged.contains(openings.positions.get(i))) {
                drops.add(i);
            }
        }
    }

    private void sortFarthestFirst(List<Integer> open, MineOpenings openings, int wave) {
        int jitter = layout.waves().jitter() - 1;
        int salt = layout.salts().waveOrder() + wave;
        open.sort(Comparator.comparingLong(i -> {
            BlockPos pos = openings.positions.get(i);
            return -nearestCentre(pos) + (MistyCaves.mix(pos.getX(), pos.getZ(), salt) & jitter);
        }));
    }

    private long nearestCentre(BlockPos pos) {
        long best = Long.MAX_VALUE;
        for (BlockPos centre : centres) {
            long dx = pos.getX() - centre.getX();
            long dz = pos.getZ() - centre.getZ();
            best = Math.min(best, (long) Math.sqrt(dx * dx + dz * dz));
        }
        return best;
    }

    private Optional<List<StructurePiece>> layoutFrom(BlockPos opening, Direction out, int wave, int limit, List<BlockBox> taken, JigsawAssembler.Fit accept) {
        MineLayout.Waves waves = layout.waves();
        int size = waves.sizeMin() + (MistyCaves.mix(opening.getX(), opening.getZ(), layout.salts().waveSize() + wave) & MASK_8) % waves.sizeSpread();
        List<StructurePiece> grown = hooks.assemble(Pool.CORRIDORS, opening.offset(out), out.getOpposite(), size, limit, taken, accept, session::capFits,
                random(opening, layout.salts().waveLayout() + wave));
        return grown.size() >= waves.minPieces() ? Optional.of(grown) : Optional.empty();
    }

    // two ends facing each other across a block or three of rock are joined by a tunnel, else the paths run side by
    // side, and the plug or end that would close each of them seals the wall between them
    void joinNearbyEnds() {
        MineOpenings openings = new MineOpenings(session, pieces);
        List<StructurePiece> tunnels = new ArrayList<>();
        for (int i = 0; i < openings.size(); i++) {
            Direction out = openings.facings.get(i);
            BlockPos opening = openings.positions.get(i);
            if (out.getAxis() == Direction.Axis.Y || openings.connected(i) || joined.contains(opening)) continue;
            for (int distance = 2; distance <= layout.shape().joinMax(); distance++) {
                int other = openings.indexAt(opening.offset(out, distance));
                if (other < 0 || openings.facings.get(other) != out.getOpposite() || openings.owners.get(other).equals(openings.owners.get(i))
                        || joined.contains(openings.positions.get(other))) continue;
                MineTunnelPiece tunnel = tunnel(opening, out, 1, distance - 1, opening.getY() - 1);
                if (!rockUnder(tunnel.getBoundingBox())) break;
                link(pieces.get(openings.owners.get(i)), pieces.get(openings.owners.get(other)), tunnel);
                tunnels.add(tunnel);
                joined.add(opening);
                joined.add(openings.positions.get(other));
                break;
            }
        }
        pieces.addAll(tunnels);
    }

    // the piece between two others, so removing either side doesn't orphan it and it doesn't orphan them
    void link(StructurePiece a, StructurePiece b, StructurePiece between) {
        session.links.computeIfAbsent(a, key -> new ArrayList<>()).add(between);
        session.links.computeIfAbsent(b, key -> new ArrayList<>()).add(between);
        session.links.computeIfAbsent(between, key -> new ArrayList<>()).add(a);
        session.links.get(between).add(b);
    }

    // a 3 wide, 3 tall tunnel with its floor row, from the cell this far to the cell that far out from the opening
    static MineTunnelPiece tunnel(BlockPos opening, Direction out, int from, int to, int floorY) {
        BlockPos first = opening.offset(out, from);
        BlockPos last = opening.offset(out, to);
        int sideX = Math.abs(out.getOffsetZ());
        int sideZ = Math.abs(out.getOffsetX());
        return new MineTunnelPiece(new BlockBox(
                Math.min(first.getX(), last.getX()) - sideX, floorY, Math.min(first.getZ(), last.getZ()) - sideZ,
                Math.max(first.getX(), last.getX()) + sideX, floorY + TUNNEL_HEIGHT, Math.max(first.getZ(), last.getZ()) + sideZ));
    }

    // rock under every cell of the tunnel's floor, so a join never bridges a hole
    private boolean rockUnder(BlockBox box) {
        for (int x = box.getMinX(); x <= box.getMaxX(); x++) {
            for (int z = box.getMinZ(); z <= box.getMaxZ(); z++) {
                if (!session.probe.solid(x, box.getMinY() - 1, z)) return false;
            }
        }
        return true;
    }

    // level connectors lead somewhere or go. A level piece (exits at two heights) needs both connected, a hub or
    // crossing with an exit well above its floor gets something attached there when it can, else keeps the exit
    void sealLevels() {
        for (int round = 0; round < layout.shape().sealRounds(); round++) {
            MineOpenings openings = new MineOpenings(session, pieces);
            List<BlockBox> taken = boxesOf(pieces);
            boolean changed = false;
            for (int piece = roots; piece < pieces.size() && !changed; piece++) {
                changed = sealPiece(openings, taken, piece, round);
            }
            if (!changed) return;
        }
    }

    // true when something was attached or the piece was removed
    private boolean sealPiece(MineOpenings openings, List<BlockBox> taken, int piece, int round) {
        MineLayout.Shape shape = layout.shape();
        List<Integer> own = new ArrayList<>();
        int lowest = Integer.MAX_VALUE;
        int highest = Integer.MIN_VALUE;
        for (int j = openings.from(piece); j < openings.to(piece); j++) {
            if (openings.facings.get(j).getAxis() == Direction.Axis.Y) continue;
            own.add(j);
            lowest = Math.min(lowest, openings.positions.get(j).getY());
            highest = Math.max(highest, openings.positions.get(j).getY());
        }
        if (highest - lowest < shape.verticalRise()) return false;
        // the bottom exit of a pit and both exits of a level piece are where a ladder or stair leads: they have to connect
        List<Integer> low = new ArrayList<>();
        List<Integer> high = new ArrayList<>();
        for (int j : own) {
            if (openings.positions.get(j).getY() <= lowest + shape.lowBand()) low.add(j);
            if (openings.positions.get(j).getY() >= lowest + shape.verticalRise()) high.add(j);
        }
        boolean required = low.size() == 1;
        int before = pieces.size();
        // both sets of exits are tried, the high ones first, before a piece that can't be sealed goes
        boolean sealed = sealExits(openings, taken, high, round, required && high.size() == 1)
                & sealExits(openings, taken, required ? low : List.of(), round, true);
        if (!sealed) {
            removeWithOrphans(piece);
            return true;
        }
        return pieces.size() > before;
    }

    // something attached to each exit not yet connected; false when one that must connect got nothing
    private boolean sealExits(MineOpenings openings, List<BlockBox> taken, List<Integer> exits, int round, boolean mustConnect) {
        boolean sealed = true;
        for (int j : exits) {
            if (openings.connected(j) || joined.contains(openings.positions.get(j))) continue;
            if (!attachSomething(openings.positions.get(j), openings.facings.get(j), taken, round) && mustConnect) sealed = false;
        }
        return sealed;
    }

    // a growth layout from the opening, or else a single dead end
    private boolean attachSomething(BlockPos opening, Direction out, List<BlockBox> taken, int round) {
        MineLayout.Salts salts = layout.salts();
        Optional<List<StructurePiece>> grown = layoutFrom(opening, out, salts.attachWaveBase() + round, Integer.MAX_VALUE, taken, session::capFits);
        if (grown.isEmpty()) {
            List<StructurePiece> end = hooks.assemble(Pool.ENDS, opening.offset(out), out.getOpposite(), 1, Integer.MAX_VALUE, taken, session::capFits, session::capFits,
                    random(opening, salts.end() + round));
            grown = end.isEmpty() ? Optional.empty() : Optional.of(end);
        }
        if (grown.isEmpty()) return false;
        addAll(taken, grown.get());
        return true;
    }

    // facing rock: dead end or rubble plug (even over rock), both need rock under. Cave air, bridged, joined and
    // vertical openings stay open. A piece nothing fits at goes with whatever hangs off it, and its neighbours are rechecked
    void capOpenings() {
        for (int round = 0; round < layout.shape().capRounds(); round++) {
            MineOpenings openings = new MineOpenings(session, pieces);
            List<BlockBox> taken = boxesOf(pieces);
            List<StructurePiece> added = new ArrayList<>();
            List<StructurePiece> doomed = new ArrayList<>();
            for (int i = 0; i < openings.size(); i++) {
                Direction out = openings.facings.get(i);
                BlockPos opening = openings.positions.get(i);
                if (out.getAxis() == Direction.Axis.Y || bridged.contains(opening) || joined.contains(opening) || openings.connected(i)
                        || !facesRock(opening, out, taken)) continue;
                List<StructurePiece> cap = capFor(opening, out, taken);
                if (cap.isEmpty() && openings.owners.get(i) >= roots) doomed.add(pieces.get(openings.owners.get(i)));
                cap.forEach(piece -> taken.add(piece.getBoundingBox()));
                added.addAll(cap);
            }
            pieces.addAll(added);
            if (doomed.isEmpty()) return;
            for (StructurePiece piece : doomed) {
                int index = pieces.indexOf(piece);
                if (index >= roots) removeWithOrphans(index);
            }
        }
    }

    // a dead end, or else a plug
    private List<StructurePiece> capFor(BlockPos opening, Direction out, List<BlockBox> taken) {
        MineLayout.Salts salts = layout.salts();
        List<StructurePiece> cap = hooks.assemble(Pool.ENDS, opening.offset(out), out.getOpposite(), 1, Integer.MAX_VALUE, taken, session::capFits, session::capFits,
                random(opening, salts.capEnd()));
        if (!cap.isEmpty()) return cap;
        return hooks.assemble(Pool.PLUGS, opening.offset(out), out.getOpposite(), 1, Integer.MAX_VALUE, taken,
                (box, origin, floor) -> session.inBand(box) && session.floored(box) && !overlaps(box, taken), session::capFits, random(opening, salts.capPlug()));
    }

    // mostly terrain rock in the 3 by 3 cells beyond the opening. One facing another piece stays a blocked alcove
    private boolean facesRock(BlockPos opening, Direction out, List<BlockBox> taken) {
        BlockPos front = opening.offset(out);
        int sideX = out.getOffsetZ();
        int sideZ = out.getOffsetX();
        int solid = 0;
        int piece = 0;
        for (int side = -1; side <= 1; side++) {
            for (int up = 0; up <= 2; up++) {
                int x = front.getX() + sideX * side;
                int y = front.getY() + up;
                int z = front.getZ() + sideZ * side;
                if (inside(taken, x, y, z)) {
                    piece++;
                } else if (session.probe.solid(x, y, z)) {
                    solid++;
                }
            }
        }
        int rock = layout.shape().rockCells();
        return piece < rock && solid >= rock;
    }

    private static boolean inside(List<BlockBox> boxes, int x, int y, int z) {
        for (BlockBox box : boxes) {
            if (box.contains(x, y, z)) return true;
        }
        return false;
    }

    // drops the piece and whatever no root reaches any more without it
    void removeWithOrphans(int index) {
        List<StructurePiece> before = reachable();
        session.links.remove(pieces.remove(index));
        Set<StructurePiece> after = Collections.newSetFromMap(new IdentityHashMap<>());
        after.addAll(reachable());
        for (StructurePiece piece : before) {
            if (!after.contains(piece)) pieces.remove(piece);
        }
    }

    // pieces linked to a root through jigsaws, tunnels, passages or bridges
    private List<StructurePiece> reachable() {
        List<StructurePiece> result = new ArrayList<>();
        if (pieces.isEmpty()) return result;
        Map<StructurePiece, Integer> indices = indices();
        MineOpenings openings = new MineOpenings(session, pieces);
        Map<BlockPos, Integer> at = ownersAt(openings);
        boolean[] seen = new boolean[pieces.size()];
        Deque<Integer> queue = new ArrayDeque<>();
        for (int r = 0; r < Math.min(roots, pieces.size()); r++) {
            seen[r] = true;
            queue.add(r);
        }
        while (!queue.isEmpty()) {
            int index = queue.poll();
            result.add(pieces.get(index));
            for (int next : neighbours(indices, openings, at, index)) {
                if (seen[next]) continue;
                seen[next] = true;
                queue.add(next);
            }
        }
        return result;
    }

    // the piece each opening belongs to, by the opening's cell
    static Map<BlockPos, Integer> ownersAt(MineOpenings openings) {
        Map<BlockPos, Integer> at = new HashMap<>();
        for (int j = 0; j < openings.size(); j++) at.put(openings.positions.get(j), openings.owners.get(j));
        return at;
    }

    Map<StructurePiece, Integer> indices() {
        Map<StructurePiece, Integer> indices = new IdentityHashMap<>();
        for (int i = 0; i < pieces.size(); i++) indices.put(pieces.get(i), i);
        return indices;
    }

    // the pieces linked to this one, then those its jigsaws open onto
    List<Integer> neighbours(Map<StructurePiece, Integer> indices, MineOpenings openings, Map<BlockPos, Integer> at, int index) {
        List<Integer> result = new ArrayList<>();
        for (StructurePiece linked : session.links.getOrDefault(pieces.get(index), List.of())) {
            Integer other = indices.get(linked);
            if (other != null) result.add(other);
        }
        for (int j = openings.from(index); j < openings.to(index); j++) {
            Integer other = at.get(openings.positions.get(j).offset(openings.facings.get(j)));
            if (other != null) result.add(other);
        }
        return result;
    }

    void addAll(List<BlockBox> taken, List<StructurePiece> added) {
        added.forEach(piece -> taken.add(piece.getBoundingBox()));
        pieces.addAll(added);
    }

    static List<BlockBox> boxesOf(List<StructurePiece> pieces) {
        List<BlockBox> boxes = new ArrayList<>(pieces.size());
        pieces.forEach(piece -> boxes.add(piece.getBoundingBox()));
        return boxes;
    }

    static boolean overlaps(BlockBox box, List<BlockBox> others) {
        for (BlockBox other : others) {
            if (box.intersects(other)) return true;
        }
        return false;
    }
}
