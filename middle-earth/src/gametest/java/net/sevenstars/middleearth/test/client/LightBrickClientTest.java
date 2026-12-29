package net.sevenstars.middleearth.test.client;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import com.mojang.blaze3d.systems.RenderSystem;
import net.minecraft.block.Blocks;
import net.minecraft.client.gl.CompiledShaderPipeline;
import net.minecraft.client.gl.RenderPipelines;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.Heightmap;
import net.sevenstars.middleearth.client.MapPreparationScreen;
import net.sevenstars.middleearth.client.light.LightBrickAtlas;
import net.sevenstars.middleearth.client.light.MeLightPath;
import net.sevenstars.middleearth.client.render.BrickSamplerUnits;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.generation.map.MapPreparation;
import org.lwjgl.opengl.GL33C;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Coloured light on open ground: a flat grass floor in full sky, seen from straight above at noon, must light evenly
 * and brightly. The floor floats high over low land, so no terrain shades it and no water can flow onto it. Its section
 * holds a real light brick, so a brick read along the wrong axis shows as dark bands across it. Each row and each
 * column of the shot is averaged (which evens out the grass texture); the spread of those averages, relative to
 * their mean, must stay small, and the mean itself must be daylight, so an evenly dark floor can't pass. It also checks
 * that setting the brick sampler units leaves no GL error when the program bound before was deleted, as on a reload.
 */
public class LightBrickClientTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("middle-earth-light-test");
    private static final String DIM = DimensionRegistryME.ME_DIMENSION_ID.toString();
    // low river land, far under the floor
    private static final int X = 108100, Z = 40400;
    // from EYE blocks up, a 16:9 view at the default field of view sees about 23 blocks either side, inside HALF
    private static final int FLOOR = 400, HALF = 32;
    private static final double EYE = 18;
    // banded light leaves half the floor near black, a spread near 1; even light and grass texture stay well under this
    private static final double MAX_SPREAD = 0.25;
    // sunlit grass from above averages well over this (of 255); night, shade or a missing floor fall far below it
    private static final double MIN_MEAN_LUMA = 60;
    private static final int SETTLE_TICKS = 200, LOAD_TICKS = 20 * 120;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.waitFor(client -> MapPreparation.isReady(), 20 * 60 * 30);
        if (MapPreparation.failure() != null) throw new AssertionError("map preparation failed", MapPreparation.failure());
        ctx.waitFor(client -> client.currentScreen != null && !(client.currentScreen instanceof MapPreparationScreen), 20 * 60);
        ctx.waitTicks(40);
        if (ctx.computeOnClient(client -> client.currentScreen.getClass().getSimpleName().equals("HardwarePopupScreen")))
            ctx.clickScreenButton("gui.yes");
        try (TestSingleplayerContext sp = ctx.worldBuilder().adjustSettings(creator -> creator.setCheatsEnabled(true)).create()) {
            ctx.runOnClient(client -> {
                client.options.getCloudRenderMode().setValue(CloudRenderMode.OFF);
                client.options.hudHidden = true;
            });
            command(sp, "gamemode spectator @a");
            command(sp, "time set noon");
            command(sp, "weather clear");
            command(sp, String.format(Locale.ROOT, "execute in %s run tp @a %d %.1f %d 0 90", DIM, X, FLOOR + EYE, Z));
            ctx.waitFor(client -> client.world != null && client.currentScreen == null
                    && client.world.getRegistryKey().equals(DimensionRegistryME.ME_WORLD_KEY), LOAD_TICKS);
            // the fills need the chunks loaded on the server
            sp.getClientWorld().waitForChunksRender(LOAD_TICKS);
            buildFloor(ctx, sp);
            sp.getClientWorld().waitForChunksRender(LOAD_TICKS);
            ctx.waitTicks(SETTLE_TICKS);
            checkBrickPath(ctx);
            checkDeletedProgramRestore(ctx);
            Path shot = ctx.takeScreenshot(TestScreenshotOptions.of("light_brick_open_ground").disableCounterPrefix());
            BufferedImage image = read(shot);
            double mean = meanLuma(image), spread = spread(image);
            LOG.info("Open-ground light: mean luma {} (at least {}), spread {} (at most {})", mean, MIN_MEAN_LUMA, spread, MAX_SPREAD);
            if (mean < MIN_MEAN_LUMA)
                throw new AssertionError(String.format(Locale.ROOT, "open ground too dark: mean luma %.1f under %.0f", mean, MIN_MEAN_LUMA));
            if (spread > MAX_SPREAD)
                throw new AssertionError(String.format(Locale.ROOT, "open ground lit unevenly: spread %.3f over %.2f", spread, MAX_SPREAD));
        }
    }

    // a grass floor on a stone layer, open sky above; each fill stays under the command's block limit
    private static void buildFloor(ClientGameTestContext ctx, TestSingleplayerContext sp) {
        int x0 = X - HALF, x1 = X + HALF, z0 = Z - HALF, z1 = Z + HALF;
        fill(sp, x0, FLOOR - 1, z0, x1, FLOOR - 1, z1, "stone");
        fill(sp, x0, FLOOR, z0, x1, FLOOR, z1, "grass_block");
        ctx.waitTicks(2);
        boolean placed = sp.getServer().computeOnServer(server -> server.getWorld(DimensionRegistryME.ME_WORLD_KEY)
                .getBlockState(new BlockPos(X, FLOOR, Z)).isOf(Blocks.GRASS_BLOCK));
        if (!placed) throw new AssertionError("the floor wasn't placed");
        int top = sp.getServer().computeOnServer(server -> server.getWorld(DimensionRegistryME.ME_WORLD_KEY)
                .getTopY(Heightmap.Type.MOTION_BLOCKING, X, Z));
        if (top > FLOOR + 1) throw new AssertionError("something stands over the floor, up to y " + top);
        LOG.info("Floor at y {}, open sky above", FLOOR);
    }

    private static void fill(TestSingleplayerContext sp, int x0, int y0, int z0, int x1, int y1, int z1, String block) {
        command(sp, String.format(Locale.ROOT, "execute in %s run fill %d %d %d %d %d %d %s", DIM, x0, y0, z0, x1, y1, z1, block));
    }

    // the floor must be read from a real brick, or the shot proves nothing
    private static void checkBrickPath(ClientGameTestContext ctx) {
        boolean active = ctx.computeOnClient(client -> MeLightPath.active());
        if (!active) throw new AssertionError("coloured light path is off; the test can't see the bricks");
        long section = ChunkSectionPos.asLong(X >> 4, FLOOR >> 4, Z >> 4);
        int lookup = ctx.computeOnClient(client -> LightBrickAtlas.lookup(section));
        if (lookup < 0) throw new AssertionError("the floor's section has no brick (lookup " + lookup + ")");
    }

    // a resource reload deletes the bound program; binding the brick units must not try to restore it afterwards
    private static void checkDeletedProgramRestore(ClientGameTestContext ctx) {
        int error = ctx.computeOnClient(client -> {
            int original = GL33C.glGetInteger(GL33C.GL_CURRENT_PROGRAM);
            int terrain = terrainProgram();
            int doomed = trivialProgram();
            GL33C.glUseProgram(doomed);
            GL33C.glDeleteProgram(doomed);
            drainGlErrors();
            BrickSamplerUnits.bind(terrain);
            BrickSamplerUnits.bind(ShaderProgram.INVALID.getGlRef());
            int raised = GL33C.glGetError();
            GL33C.glUseProgram(original);
            return raised;
        });
        if (error != GL33C.GL_NO_ERROR)
            throw new AssertionError("binding brick units after a deleted program raised GL error 0x" + Integer.toHexString(error));
    }

    private static int terrainProgram() {
        if (!(RenderSystem.getDevice().precompilePipeline(RenderPipelines.SOLID_TERRAIN) instanceof CompiledShaderPipeline compiled))
            throw new AssertionError("the terrain pipeline isn't a GL program");
        int program = compiled.program().getGlRef();
        if (GL33C.glGetUniformLocation(program, "MeLightBricks") < 0)
            throw new AssertionError("the terrain program has no MeLightBricks sampler; the check would prove nothing");
        return program;
    }

    // the smallest program that links, so it can be bound
    private static int trivialProgram() {
        int shader = GL33C.glCreateShader(GL33C.GL_VERTEX_SHADER);
        GL33C.glShaderSource(shader, "#version 330 core\nvoid main() { gl_Position = vec4(0.0); }\n");
        GL33C.glCompileShader(shader);
        int program = GL33C.glCreateProgram();
        GL33C.glAttachShader(program, shader);
        GL33C.glLinkProgram(program);
        GL33C.glDeleteShader(shader);
        if (GL33C.glGetProgrami(program, GL33C.GL_LINK_STATUS) == GL33C.GL_FALSE)
            throw new AssertionError("test program didn't link: " + GL33C.glGetProgramInfoLog(program));
        return program;
    }

    private static void drainGlErrors() {
        while (GL33C.glGetError() != GL33C.GL_NO_ERROR) {
            // clear errors left by earlier calls, so only the code under test is judged
        }
    }

    private static BufferedImage read(Path shot) {
        try {
            return ImageIO.read(shot.toFile());
        } catch (IOException e) {
            throw new AssertionError("couldn't read screenshot " + shot, e);
        }
    }

    private static double meanLuma(BufferedImage image) {
        double sum = 0;
        for (int y = 0; y < image.getHeight(); y++)
            for (int x = 0; x < image.getWidth(); x++) sum += luma(image.getRGB(x, y));
        return sum / ((double) image.getWidth() * image.getHeight());
    }

    // the larger of the row and column spreads: (max - min) of the averages over their mean
    private static double spread(BufferedImage image) {
        int w = image.getWidth(), h = image.getHeight();
        double[] rows = new double[h], cols = new double[w];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                double luma = luma(image.getRGB(x, y));
                rows[y] += luma / w;
                cols[x] += luma / h;
            }
        return Math.max(relativeRange(rows), relativeRange(cols));
    }

    private static double relativeRange(double[] values) {
        double min = Double.MAX_VALUE, max = 0, sum = 0;
        for (double v : values) {
            min = Math.min(min, v);
            max = Math.max(max, v);
            sum += v;
        }
        double mean = sum / values.length;
        return mean <= 0 ? 1 : (max - min) / mean;
    }

    private static double luma(int rgb) {
        return 0.299 * (rgb >> 16 & 255) + 0.587 * (rgb >> 8 & 255) + 0.114 * (rgb & 255);
    }

    private static void command(TestSingleplayerContext sp, String command) {
        LOG.info("/{}", command);
        sp.getServer().runCommand(command);
    }
}
