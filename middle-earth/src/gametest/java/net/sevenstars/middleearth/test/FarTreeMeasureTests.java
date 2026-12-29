package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.generation.worldfeatures.tree.far.FarTreeProbe;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Measures the far tree summaries on real generation: bytes per chunk, the cost of recording a tree, the cost of
 * building a player's batch, and from those a modelled budget for a server of 100 players. It also checks that the
 * table reads back from disk exactly as recorded. Runs only when asked (-Dmiddleearth.farTreeMeasure=true, with
 * -Dmiddleearth.farTrees=true) on a freshly made world; other runs pass over it. Writes far_tree_measure.txt, and
 * far_tree_profiles/ with each species' measured crown profile for far views to draw from.
 */
public class FarTreeMeasureTests {
    // the batch-7 density plots: Lonely Mountain foothills and Fangorn, first chunk x and z, 8 chunks a side
    private static final int[][] SITES = {{7990, 2799}, {6075, 5265}};
    private static final String[] NAMES = {"lonely_mountain_foothills", "fangorn"};
    private static final int SIDE = 8;

    @GameTest(maxTicks = 1200)
    public void farTreeMeasure(TestContext ctx) {
        if (!Boolean.getBoolean("middleearth.farTreeMeasure")) {
            ctx.complete();
            return;
        }
        ServerWorld me = ctx.getWorld().getServer().getWorld(DimensionRegistryME.ME_WORLD_KEY);
        ctx.assertTrue(me != null, "no Middle-earth world");
        ctx.assertTrue(FarTreeProbe.enabled(), "start the run with -Dmiddleearth.farTrees=true");
        site(ctx, me, 0, new StringBuilder());
    }

    // one plot a tick, so no single tick generates more than about a hundred chunks
    private void site(TestContext ctx, ServerWorld me, int i, StringBuilder out) {
        if (i < SITES.length) {
            out.append(FarTreeProbe.measureSite(me, NAMES[i], SITES[i][0], SITES[i][1], SIDE)).append('\n');
            ctx.waitAndRun(1, () -> site(ctx, me, i + 1, out));
            return;
        }
        String roundTrip = FarTreeProbe.roundTrip(me, SITES[0][0], SITES[0][1], SIDE);
        out.append(roundTrip).append('\n').append(FarTreeProbe.budget(me, SITES[0][0] + SIDE / 2, SITES[0][1] + SIDE / 2)).append('\n');
        try {
            out.append(FarTreeProbe.profiles(me, SITES, SIDE, Path.of("far_tree_profiles"))).append('\n');
            out.append(FarTreeProbe.standing(me, SITES, SIDE)).append('\n').append(FarTreeProbe.snapshots()).append('\n');
            Files.writeString(Path.of("far_tree_measure.txt"), out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        ctx.assertTrue(roundTrip.startsWith("ROUND-TRIP OK"), roundTrip);
        ctx.complete();
    }
}
