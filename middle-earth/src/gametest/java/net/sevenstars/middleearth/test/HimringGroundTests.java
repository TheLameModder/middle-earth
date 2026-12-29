package net.sevenstars.middleearth.test;

import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.structure.StructureContext;
import net.minecraft.test.TestContext;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.MathHelper;
import net.sevenstars.middleearth.features.generation.chunkgen.MiddleEarthChunkGenerator;
import net.sevenstars.middleearth.features.generation.ruins.HimringFortressPiece;
import net.sevenstars.middleearth.features.generation.ruins.HimringLayout;
import net.sevenstars.middleearth.features.generation.ruins.MoundGround;

/** The Himring mound set from data raises the same hill the fortress always stood on, a saved ground piece reloads to
 * the hill it was made with, and the fortress's settings survive their codecs. */
public class HimringGroundTests {
    private static final BlockPos CENTER = new BlockPos(22272, 140, 35360);
    private static final int FLOOR = 140;
    private static final float RUN = 40;
    private static final float EPSILON = 1e-4f;
    private static final int[][] SPOTS = {{0, 0}, {20, -7}, {33, 0}, {40, 25}, {66, 0}, {70, 3}, {-90, 40}, {120, -110}, {144, 0}, {160, 160}};
    private static final float[] HEIGHTS = {-30, 0, 12, 60, 200};

    @GameTest
    public void moundRaisesTheOldHill(TestContext context) {
        for (int[] spot : SPOTS)
            for (float height : HEIGHTS) {
                float now = MoundGround.HIMRING.shape(CENTER, FLOOR, RUN, CENTER.getX() + spot[0], CENTER.getZ() + spot[1], height);
                float before = oldHill(CENTER.getX() + spot[0], CENTER.getZ() + spot[1], height);
                context.assertTrue(Math.abs(now - before) < EPSILON, "the mound differs at " + spot[0] + "," + spot[1] + " from height " + height + ": " + now + " vs " + before);
            }
        context.complete();
    }

    @GameTest
    public void groundPieceReloadsTheSameHill(TestContext context) {
        StructureContext structures = StructureContext.from(context.getWorld());
        MoundGround wider = new MoundGround(40, 80, 4, 3, 3, 20, 50, 0.1f, 5, 12, 48, MoundGround.HIMRING.footing());
        HimringFortressPiece piece = new HimringFortressPiece(CENTER, FLOOR, BlockRotation.CLOCKWISE_90, RUN, wider);
        NbtCompound nbt = piece.toNbt(structures);
        HimringFortressPiece reloaded = (HimringFortressPiece) HimringFortressPiece.TYPE.load(structures, nbt);
        for (int[] spot : SPOTS) {
            int x = CENTER.getX() + spot[0], z = CENTER.getZ() + spot[1];
            context.assertTrue(reloaded.shapeGround(x, z, 12) == piece.shapeGround(x, z, 12), "a saved piece reloads to a different hill at " + spot[0] + "," + spot[1]);
        }
        context.assertTrue(reloaded.getBoundingBox().equals(piece.getBoundingBox()), "a saved piece reloads with a different box");
        context.complete();
    }

    @GameTest
    public void fortressSettingsSurviveTheirCodecs(TestContext context) {
        var ops = context.getWorld().getRegistryManager().getOps(JsonOps.INSTANCE);
        MoundGround ground = MoundGround.CODEC.parse(ops, MoundGround.CODEC.encodeStart(ops, MoundGround.HIMRING).getOrThrow()).getOrThrow();
        HimringLayout layout = HimringLayout.CODEC.parse(ops, HimringLayout.CODEC.encodeStart(ops, HimringLayout.HIMRING).getOrThrow()).getOrThrow();
        context.assertTrue(ground.equals(MoundGround.HIMRING), "the mound changed through its codec");
        context.assertTrue(layout.equals(HimringLayout.HIMRING), "the layout changed through its codec");
        context.complete();
    }

    // the hill exactly as the fortress piece shaped it before its settings moved to data
    private static float oldHill(int x, int z, float height) {
        int dx = x - CENTER.getX(), dz = z - CENTER.getZ();
        int reach = 66 + Math.round(64 * 1.2f) + 2;
        if (Math.abs(dx) > reach || Math.abs(dz) > reach) return height;
        int ax = Math.abs(dx), az = Math.abs(dz);
        double d = Math.max(Math.max(ax, az), (ax + az) / Math.sqrt(2));
        float level = (d <= 33 ? FLOOR : FLOOR - 3) - 1 - MiddleEarthChunkGenerator.DIRT_HEIGHT;
        if (d <= 66) return level;
        double a = Math.atan2(dz, dx);
        double phase = (CENTER.asLong() & 1023) / 163.0;
        double length = RUN * (1 + 0.2 * (0.65 * Math.sin(3 * a + phase) + 0.35 * Math.sin(7 * a + 2.3 * phase)));
        double round = MathHelper.lerp(MathHelper.clamp((d - 66) / length, 0, 1), d, Math.sqrt((double) dx * dx + dz * dz));
        double s = MathHelper.clamp((round - 66) / length, 0, 1);
        float hold = (float) (1 - s * s * (3 - 2 * s));
        float shore = MathHelper.clamp((MiddleEarthChunkGenerator.DIRT_HEIGHT + height - MiddleEarthChunkGenerator.WATER_HEIGHT) / 4, 0, 1);
        return height + (level - height) * hold * shore;
    }
}
