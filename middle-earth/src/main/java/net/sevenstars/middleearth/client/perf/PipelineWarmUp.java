package net.sevenstars.middleearth.client.perf;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.systems.RenderSystem;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.world.LevelLoadingScreen;
import net.sevenstars.middleearth.client.settings.ShaderPacks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.List;

/**
 * Warms the game up while the world-loading screen shows, so the first frames in the world don't pay for it: the
 * render classes in CLASSES are initialised (their first load would otherwise grow metaspace mid-play and bring a
 * collection), and every render pipeline those classes hold in static fields is compiled now rather than on its first
 * draw. The work is spread over the screen's frames, WORK_NANOS a frame, so the screen keeps moving. Skipped under a
 * shader pack, which compiles its own programs. A pipeline that fails to compile is logged and left to vanilla's lazy
 * path, exactly as before.
 */
@Environment(EnvType.CLIENT)
public final class PipelineWarmUp {
    private static final Logger LOGGER = LoggerFactory.getLogger("middle-earth/warm-up");
    // our own classes that hold render pipelines; fixed here, never read from a resource pack
    private static final List<String> CLASSES = List.of(
            "net.sevenstars.middleearth.client.sky.NightSky",
            "net.sevenstars.middleearth.client.clouds.MeCloudRenderer",
            "net.sevenstars.middleearth.client.lod.LodRenderer",
            "net.sevenstars.middleearth.client.lod.LodTreeCards",
            "net.sevenstars.middleearth.client.render.CompactTerrain",
            "net.sevenstars.middleearth.client.render.HiZ",
            "net.sevenstars.middleearth.client.shadows.MeShadowMaps",
            "net.sevenstars.middleearth.client.shadows.MeLightShadows",
            "net.sevenstars.middleearth.client.shadows.MeShadows");
    private static final long WORK_NANOS = 8_000_000L;

    private static final ArrayDeque<String> classes = new ArrayDeque<>();
    private static final ArrayDeque<RenderPipeline> pipelines = new ArrayDeque<>();
    private static boolean running;
    // the loading screen being worked behind; re-inits on resize would hook it twice
    private static Screen hooked;
    private static int compiled, failed, initialised;
    private static long spentNanos;

    private PipelineWarmUp() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (!(screen instanceof LevelLoadingScreen) || screen == hooked) return;
            hooked = screen;
            start();
            ScreenEvents.afterRender(screen).register((s, context, mouseX, mouseY, delta) -> step());
            ScreenEvents.remove(screen).register(s -> hooked = null);
        });
    }

    private static void start() {
        if (running || ShaderPacks.inUse()) return;
        classes.clear();
        pipelines.clear();
        classes.addAll(CLASSES);
        compiled = failed = initialised = 0;
        spentNanos = 0;
        running = !classes.isEmpty();
    }

    private static void step() {
        if (!running) return;
        long start = System.nanoTime(), end = start + WORK_NANOS;
        while (System.nanoTime() < end) {
            String name = classes.poll();
            if (name != null) {
                initialise(name);
                continue;
            }
            RenderPipeline pipeline = pipelines.poll();
            if (pipeline == null) {
                finish(System.nanoTime() - start);
                return;
            }
            compile(pipeline);
        }
        spentNanos += System.nanoTime() - start;
    }

    private static void finish(long lastStep) {
        running = false;
        spentNanos += lastStep;
        LOGGER.info("Warm-up: {} classes initialised, {} pipelines compiled ({} failed) in {} ms", initialised, compiled, failed,
                spentNanos / 1_000_000L);
    }

    private static void initialise(String name) {
        try {
            Class<?> type = Class.forName(name, true, PipelineWarmUp.class.getClassLoader());
            initialised++;
            collectPipelines(type);
        } catch (ClassNotFoundException e) {
            LOGGER.warn("Warm-up class {} is missing; the list is out of date", name);
        } catch (LinkageError e) {
            LOGGER.warn("Warm-up couldn't initialise {}", name, e);
        }
    }

    private static void collectPipelines(Class<?> type) {
        for (Field field : type.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers()) || field.getType() != RenderPipeline.class) continue;
            try {
                field.setAccessible(true);
                if (field.get(null) instanceof RenderPipeline pipeline) pipelines.add(pipeline);
            } catch (IllegalAccessException | RuntimeException e) {
                LOGGER.debug("Warm-up couldn't read {}.{}", type.getName(), field.getName(), e);
            }
        }
    }

    private static void compile(RenderPipeline pipeline) {
        if (RenderSystem.getDevice().precompilePipeline(pipeline).isValid()) {
            compiled++;
        } else {
            failed++;
            LOGGER.warn("Warm-up: pipeline {} didn't compile; it will be tried again when first drawn", pipeline.getLocation());
        }
    }
}
