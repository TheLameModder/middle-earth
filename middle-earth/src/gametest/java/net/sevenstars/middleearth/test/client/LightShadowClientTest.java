package net.sevenstars.middleearth.test.client;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.fabric.api.client.gametest.v1.screenshot.TestScreenshotOptions;
import net.sevenstars.middleearth.client.settings.MeOptions;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Light-source shadows seen in a real client: a sealed stone room with a torch on the floor and a one-block pillar
 * beside it, looked at from straight above. The floor patch behind the pillar is compared with the patch the same
 * distance on the open side, with Light Shadows on High and then Off. The pillar also bends the vanilla light round
 * it, so the test compares the two ratios, never raw brightness, and a driver's gamma can't move the result.
 */
public class LightShadowClientTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("middle-earth-light-shadow-test");
    private static final int HIGH = 3, OFF = 0;
    // the room's floor top and inner height, the pillar's row and how far the two patches sit from the torch, in blocks
    private static final int FLOOR = 200, ROOM_HEIGHT = 10, PILLAR = 1, PATCH = 3;
    // where the player stands: the camera lands 6 to 8 blocks above the floor, inside the room either way
    private static final double STAND = 206.0;
    // half the side of a sampled patch, in blocks
    private static final double PATCH_HALF = 0.2;
    // the shadowed patch must come out at least this much darker, relative to the same scene without the shadows
    private static final double MIN_DARKENING = 0.85;
    private static final int SETTLE_TICKS = 100;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        try (TestSingleplayerContext sp = ctx.worldBuilder().adjustSettings(creator -> creator.setCheatsEnabled(true)).create()) {
            int[] saved = ctx.computeOnClient(client -> new int[]{MeOptions.LIGHT_SHADOWS.option.getValue(), MeOptions.TARGET_FPS.getValue(),
                    MeOptions.VANILLA_VISUALS.getValue() ? 1 : 0, client.options.hudHidden ? 1 : 0});
            MeOptions.Preset preset = ctx.computeOnClient(client -> MeOptions.PRESET.getValue());
            try {
                ctx.runOnClient(client -> {
                    // fixed settings: no frame-rate governor stepping the level down mid-test
                    MeOptions.PRESET.setValue(MeOptions.Preset.CUSTOM);
                    MeOptions.TARGET_FPS.setValue(0);
                    MeOptions.VANILLA_VISUALS.setValue(false);
                    client.options.hudHidden = true;
                });
                buildRoom(sp);
                double on = ratio(ctx, sp, HIGH, "light_shadows_high");
                double off = ratio(ctx, sp, OFF, "light_shadows_off");
                LOG.info("Behind/front floor brightness: {} with Light Shadows on, {} off", fmt(on), fmt(off));
                if (!(off > 0) || !(on < off * MIN_DARKENING))
                    throw new AssertionError("no torch shadow behind the pillar: ratio " + fmt(on) + " on, " + fmt(off) + " off");
            } finally {
                ctx.runOnClient(client -> {
                    MeOptions.LIGHT_SHADOWS.option.setValue(saved[0]);
                    MeOptions.TARGET_FPS.setValue(saved[1]);
                    MeOptions.VANILLA_VISUALS.setValue(saved[2] == 1);
                    MeOptions.PRESET.setValue(preset);
                    client.options.hudHidden = saved[3] == 1;
                });
            }
        }
    }

    // a sealed room above the Overworld terrain, so no sky light reaches the floor
    private static void buildRoom(TestSingleplayerContext sp) {
        command(sp, "gamemode spectator @a");
        command(sp, "time set midnight");
        command(sp, "weather clear");
        command(sp, String.format(Locale.ROOT, "execute in minecraft:overworld run fill -6 %d -6 6 %d 6 minecraft:stone hollow", FLOOR - 1, FLOOR + ROOM_HEIGHT));
        command(sp, String.format(Locale.ROOT, "execute in minecraft:overworld run setblock 0 %d 0 minecraft:torch", FLOOR));
        command(sp, String.format(Locale.ROOT, "execute in minecraft:overworld run setblock 0 %d %d minecraft:stone", FLOOR, PILLAR));
        command(sp, String.format(Locale.ROOT, "execute in minecraft:overworld run tp @a 0.5 %.2f 0.5 0 90", STAND));
    }

    // brightness behind the pillar over brightness on the open side, at one Light Shadows level
    private static double ratio(ClientGameTestContext ctx, TestSingleplayerContext sp, int level, String name) {
        ctx.runOnClient(client -> MeOptions.LIGHT_SHADOWS.option.setValue(level));
        ctx.waitTicks(10);
        sp.getClientWorld().waitForChunksRender();
        ctx.waitTicks(SETTLE_TICKS);
        Path file = ctx.takeScreenshot(TestScreenshotOptions.of(name).disableCounterPrefix());
        LOG.info("Screenshot {}", file);
        double[] view = ctx.computeOnClient(client -> new double[]{client.gameRenderer.getCamera().getCameraPos().y,
                client.options.getFov().getValue()});
        BufferedImage image = read(file);
        double behind = patch(image, PATCH, view);
        double front = patch(image, -PATCH, view);
        return front <= 0 ? 0 : behind / front;
    }

    // mean luminance of the floor patch a distance dz south of the camera (screen up when looking straight down)
    private static double patch(BufferedImage image, double dz, double[] view) {
        double height = view[0] - FLOOR, tanHalf = Math.tan(Math.toRadians(view[1]) / 2);
        int w = image.getWidth(), h = image.getHeight();
        int cy = row(dz, height, tanHalf, h), half = Math.max(1, Math.abs(row(dz + PATCH_HALF, height, tanHalf, h) - cy));
        if (cy - half < 0 || cy + half >= h || w / 2 + half >= w)
            throw new AssertionError(String.format(Locale.ROOT, "floor patch at dz %.1f falls outside the %dx%d image (camera %.2f above the floor, fov %.0f)",
                    dz, w, h, height, view[1]));
        double sum = 0;
        int n = 0;
        for (int y = cy - half; y <= cy + half; y++) {
            for (int x = w / 2 - half; x <= w / 2 + half; x++) {
                int rgb = image.getRGB(x, y);
                sum += 0.2126 * (rgb >> 16 & 255) + 0.7152 * (rgb >> 8 & 255) + 0.0722 * (rgb & 255);
                n++;
            }
        }
        return sum / n;
    }

    private static int row(double dz, double height, double tanHalf, int h) {
        double ndc = dz / height / tanHalf;
        return (int) Math.round((1 - ndc) * 0.5 * h);
    }

    private static BufferedImage read(Path file) {
        try {
            return ImageIO.read(file.toFile());
        } catch (IOException e) {
            throw new UncheckedIOException("reading " + file, e);
        }
    }

    private static void command(TestSingleplayerContext sp, String command) {
        LOG.info("/{}", command);
        sp.getServer().runCommand(command);
    }

    private static String fmt(double v) {
        return String.format(Locale.ROOT, "%.3f", v);
    }
}
