package net.sevenstars.middleearth.features.generation.worldfeatures.tree.parts;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.WorldView;
import net.minecraft.world.biome.Biome;
import net.sevenstars.middleearth.MiddleEarth;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.BiPredicate;

/**
 * Finds the wood of one standing tree from a cut block, for Tree Feller and for woodcutters.
 * The search spreads through every touching log or generated tree piece (corners included, plus a 2-block reach
 * upward for sparse trunks), so sideways and drooping branches are found too. The stump stays: nothing below the
 * cut within 2 blocks of it is taken. A caller's check can refuse blocks (a player's beam, a structure's post):
 * those are neither taken nor spread through, and the result says one was met. A block in an unloaded chunk counts
 * as refused, so the search never loads one.
 */
public final class TreeFelling {
    /** Logs whose trees are never felled by woodcutters */
    public static final TagKey<Block> NO_FELLING_LOGS = TagKey.of(RegistryKeys.BLOCK, MiddleEarth.id("no_felling_logs"));
    /** Leaves that bear blossom or fruit, left standing when a tree's leaves are cleared */
    public static final TagKey<Block> FRUIT_LEAVES = TagKey.of(RegistryKeys.BLOCK, MiddleEarth.id("fruit_leaves"));
    /** Biomes where woodcutters fell nothing */
    public static final TagKey<Biome> NO_FELLING = TagKey.of(RegistryKeys.BIOME, MiddleEarth.id("no_felling"));
    /** Takes every tree block it meets */
    public static final BiPredicate<BlockPos, BlockState> ANY = (pos, state) -> true;

    private static final int STUMP_REACH = 2;
    private static final int UPWARD_REACH = 2;

    private TreeFelling() {
    }

    /**
     * @param blocks the tree's blocks, highest first
     * @param capped the search stopped at the limit, so the tree may be bigger
     * @param refused a tree block the caller's check refused, or an unloaded chunk, touches the tree
     */
    public record Fell(List<BlockPos> blocks, boolean capped, boolean refused) {
    }

    /** The fell for Tree Feller and woodcutters: nothing when the guard refuses the cut, else the tree, leaving built wood standing. */
    public static Fell guarded(WorldView world, BlockPos cut, int limit, BuiltWoodGuard guard) {
        if (guard.refuses(cut)) return new Fell(List.of(), false, true);
        return connected(world, cut, limit, guard);
    }

    public static Fell connected(WorldView world, BlockPos cut, int limit, BiPredicate<BlockPos, BlockState> mayTake) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        List<BlockPos> found = new ArrayList<>();
        boolean refused = false;
        seen.add(cut);
        queue.add(cut);
        BlockPos.Mutable next = new BlockPos.Mutable();
        while (!queue.isEmpty() && found.size() < limit) {
            BlockPos pos = queue.poll();
            for (int y = -1; y <= 1; y++) {
                int reach = y == 1 ? UPWARD_REACH : 1;
                for (int x = -reach; x <= reach && found.size() < limit; x++) {
                    for (int z = -reach; z <= reach && found.size() < limit; z++) {
                        if (x == 0 && y == 0 && z == 0) continue;
                        next.set(pos, x, y, z);
                        if (inStump(next, cut) || seen.contains(next)) continue;
                        if (!world.isChunkLoaded(ChunkSectionPos.getSectionCoord(next.getX()), ChunkSectionPos.getSectionCoord(next.getZ()))) {
                            refused = true;
                            continue;
                        }
                        BlockState state = world.getBlockState(next);
                        if (!TreeParts.isTreeWood(state)) continue;
                        BlockPos immutable = next.toImmutable();
                        seen.add(immutable);
                        if (!mayTake.test(immutable, state)) {
                            refused = true;
                            continue;
                        }
                        queue.add(immutable);
                        found.add(immutable);
                    }
                }
            }
        }
        found.sort((a, b) -> Integer.compare(b.getY(), a.getY()));
        return new Fell(found, found.size() >= limit, refused);
    }

    private static boolean inStump(BlockPos pos, BlockPos cut) {
        return pos.getY() < cut.getY() && Math.abs(pos.getX() - cut.getX()) <= STUMP_REACH && Math.abs(pos.getZ() - cut.getZ()) <= STUMP_REACH;
    }
}
