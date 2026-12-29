package net.sevenstars.middleearth.test;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.chunk.ChunkNibbleArray;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.perf.LayeredLightMap;
import net.sevenstars.middleearth.perf.ShardedNibbleMap;
import net.sevenstars.middleearth.perf.ShardedSnapshot;

import java.util.Random;

/**
 * The light shards' rebuild point: for publishes of 1, 4, 32 and 256 changes and a mix of them, on a full region and
 * a small one, each run long enough for 32 of the earlier rule's rebuild cycles, the entries copied per change stay
 * within 1.2 times a plain model of the adaptive rule and never pass a model of the earlier fixed rule (a rebuild at 1/32 of the shard); every snapshot reads as the live map and no
 * chain passes the layer limit. The figures are logged.
 */
public class LightRebuildTests {
    private static final int BOTTOM = -16, TOP = 60;
    private static final int PUBLISHES = 400;
    private static final double MODEL_SLACK = 1.2;
    private static final int[] SIZES = {1, 4, 32, 256};
    private static final int MIXED = -1;
    private static final int EARLIER_SHARE_SHIFT = 5;
    // a run must cover many of the fixed rule's rebuild cycles: a short one credits whichever rule hasn't rebuilt yet
    private static final int FIXED_CYCLES = 32;
    private static final double MIXED_MEAN = (1 + 4 + 32 + 256) / 4.0;

    @GameTest(maxTicks = 2400)
    public void rebuildPointBeatsTheFixedRule(TestContext context) {
        StringBuilder log = new StringBuilder("[light] copies per change (adaptive / model / fixed rule):");
        for (int regionSections : new int[]{fullRegion(), 4096}) {
            for (int c : SIZES) run(context, regionSections, c, log);
            run(context, regionSections, MIXED, log);
        }
        MiddleEarth.LOGGER.logInfoMsg(log.toString());
        context.complete();
    }

    private static int fullRegion() {
        return 256 * (TOP - BOTTOM);
    }

    private static void run(TestContext context, int sections, int c, StringBuilder log) {
        Random random = new Random(sections * 31L + c);
        ShardedNibbleMap live = new ShardedNibbleMap(BOTTOM, TOP, true);
        long[] keys = new long[sections];
        for (int i = 0; i < sections; i++) {
            keys[i] = ChunkSectionPos.asLong(i & 15, BOTTOM + i / 256, (i >> 4) & 15);
            live.put(keys[i], new ChunkNibbleArray());
        }
        long region = ShardedNibbleMap.regionKey(keys[0]);
        live.publish(new LongOpenHashSet());
        long before = live.copiedEntries();
        Model adaptive = new Model(sections, true), fixed = new Model(sections, false);
        long changes = 0;
        int publishes = publishes(sections, c);
        for (int p = 0; p < publishes; p++) {
            int n = c == MIXED ? SIZES[random.nextInt(SIZES.length)] : c;
            LongOpenHashSet changed = new LongOpenHashSet(n);
            while (changed.size() < n) changed.add(keys[random.nextInt(sections)]);
            for (long key : changed) live.put(key, new ChunkNibbleArray());
            ShardedSnapshot snapshot = live.publish(changed);
            adaptive.publish(changed);
            fixed.publish(changed);
            changes += n;
            LayeredLightMap shard = snapshot.shard(region);
            context.assertTrue(shard.depth <= ShardedNibbleMap.MAX_LAYERS, "a chain of " + shard.depth + " layers");
            for (long key : changed) context.assertTrue(snapshot.get(key) == live.get(key), "a snapshot differs from the live map");
            if (p % 50 == 0) for (long key : keys) context.assertTrue(snapshot.get(key) == live.get(key), "a snapshot differs from the live map");
        }
        double actual = (live.copiedEntries() - before) / (double) changes;
        double model = adaptive.copied / (double) changes, earlier = fixed.copied / (double) changes;
        String name = sections + " sections, " + (c == MIXED ? "mixed" : c + " a publish");
        log.append(String.format(" [%s: %.1f / %.1f / %.1f]", name, actual, model, earlier));
        context.assertTrue(actual <= model * MODEL_SLACK, name + ": " + actual + " copies per change against the model's " + model);
        context.assertTrue(actual <= earlier, name + ": " + actual + " copies per change against the fixed rule's " + earlier);
    }

    private static int publishes(int sections, int c) {
        double perPublish = c == MIXED ? MIXED_MEAN : c;
        int fixedPoint = Math.max(ShardedNibbleMap.MIN_CHANGES_BEFORE_REBUILD, sections >> EARLIER_SHARE_SHIFT);
        return Math.max(PUBLISHES, (int) Math.ceil(FIXED_CYCLES * fixedPoint / perPublish));
    }

    // a plain model of one region's publishes: what each rule copies
    private static final class Model {
        private final int sections;
        private final boolean adaptive;
        private final LongOpenHashSet sinceBase = new LongOpenHashSet();
        private int total;
        private int depth = 1;
        private double mean;
        long copied;

        Model(int sections, boolean adaptive) {
            this.sections = sections;
            this.adaptive = adaptive;
        }

        void publish(LongOpenHashSet changed) {
            int n = changed.size();
            mean += (n - mean) / 8;
            LongOpenHashSet after = new LongOpenHashSet(sinceBase);
            after.addAll(changed);
            boolean rebuild = adaptive ? after.size() > point() : total + n > Math.max(ShardedNibbleMap.MIN_CHANGES_BEFORE_REBUILD, sections >> EARLIER_SHARE_SHIFT);
            if (rebuild) {
                copied += sections;
                sinceBase.clear();
                total = 0;
                depth = 1;
            } else if (depth >= ShardedNibbleMap.MAX_LAYERS) {
                sinceBase.addAll(changed);
                copied += sinceBase.size();
                total = sinceBase.size();
                depth = 1;
            } else {
                sinceBase.addAll(changed);
                copied += n;
                total += n;
                depth++;
            }
        }

        private double point() {
            double balanced = Math.sqrt(8 * mean * sections);
            return Math.min(Math.max(ShardedNibbleMap.MIN_CHANGES_BEFORE_REBUILD, sections / 4), Math.max(ShardedNibbleMap.MIN_CHANGES_BEFORE_REBUILD, balanced));
        }
    }
}
