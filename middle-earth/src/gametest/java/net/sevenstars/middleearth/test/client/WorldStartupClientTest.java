package net.sevenstars.middleearth.test.client;

import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.fabricmc.loader.api.FabricLoader;
import net.sevenstars.middleearth.client.MapPreparationScreen;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.generation.map.MapPreparation;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Locale;

/**
 * The client plays a minute in Middle-earth, by day and then by night, so the in-world drawing paths run. Its use is a
 * startup check beside other mods: a mixin that only applies once the world draws fails here, not at the title screen.
 * It times nothing and takes no screenshot.
 */
public class WorldStartupClientTest implements FabricClientGameTest {
    private static final Logger LOG = LoggerFactory.getLogger("middle-earth-test");
    private static final String DIM = DimensionRegistryME.ME_DIMENSION_ID.toString();
    // low river land, the same ground the light-brick test uses; a spectator high over it sees sky, clouds and far land
    private static final int X = 108100, Y = 160, Z = 40400;
    private static final int LOAD_TICKS = 20 * 120, DAY_TICKS = 20 * 40, NIGHT_TICKS = 20 * 20;

    @Override
    public void runTest(ClientGameTestContext ctx) {
        ctx.waitFor(client -> MapPreparation.isReady(), 20 * 60 * 30);
        if (MapPreparation.failure() != null) throw new AssertionError("map preparation failed", MapPreparation.failure());
        ctx.waitFor(client -> client.currentScreen != null && !(client.currentScreen instanceof MapPreparationScreen), 20 * 60);
        ctx.waitTicks(40);
        if (ctx.computeOnClient(client -> client.currentScreen.getClass().getSimpleName().equals("HardwarePopupScreen")))
            ctx.clickScreenButton("gui.yes");
        LOG.info("World startup check with mods: {}", FabricLoader.getInstance().getAllMods().size());
        try (TestSingleplayerContext sp = ctx.worldBuilder().adjustSettings(creator -> creator.setCheatsEnabled(true)).create()) {
            command(sp, "gamemode spectator @a");
            command(sp, "time set noon");
            command(sp, String.format(Locale.ROOT, "execute in %s run tp @a %d %d %d 0 20", DIM, X, Y, Z));
            ctx.waitFor(client -> client.world != null && client.currentScreen == null
                    && client.world.getRegistryKey().equals(DimensionRegistryME.ME_WORLD_KEY), LOAD_TICKS);
            sp.getClientWorld().waitForChunksRender(LOAD_TICKS);
            ctx.waitTicks(DAY_TICKS);
            // night brings in the moonlit clouds and light-source shadows, which daylight never draws
            command(sp, "time set midnight");
            ctx.waitTicks(NIGHT_TICKS);
            LOG.info("World startup check: played {} ticks in Middle-earth", DAY_TICKS + NIGHT_TICKS);
        }
    }

    private static void command(TestSingleplayerContext sp, String command) {
        LOG.info("/{}", command);
        sp.getServer().runCommand(command);
    }
}
