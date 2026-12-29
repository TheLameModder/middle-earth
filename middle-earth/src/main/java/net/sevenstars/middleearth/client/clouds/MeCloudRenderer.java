package net.sevenstars.middleearth.client.clouds;

import net.sevenstars.middleearth.common.weather.WeatherFronts;
import net.sevenstars.middleearth.common.weather.sky.LayerWinds;
import net.sevenstars.middleearth.common.weather.sky.SkyDrift;
import net.sevenstars.middleearth.client.settings.PassTimer;
import net.sevenstars.middleearth.client.sky.SunPath;

import com.mojang.blaze3d.buffers.Std140Builder;
import com.mojang.blaze3d.pipeline.BlendFunction;
import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.platform.DepthTestFunction;
import com.mojang.blaze3d.systems.RenderPass;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.AddressMode;
import com.mojang.blaze3d.textures.FilterMode;
import com.mojang.blaze3d.textures.GpuTextureView;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.Framebuffer;
import net.minecraft.client.gl.MappableRingBuffer;
import net.minecraft.client.gl.SamplerCache;
import net.minecraft.client.gl.UniformType;
import net.minecraft.client.option.CloudRenderMode;
import net.minecraft.client.option.GraphicsMode;
import net.minecraft.client.render.VertexFormats;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.client.settings.MeOptions;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import org.joml.Matrix4f;

import java.util.OptionalDouble;
import java.util.OptionalInt;

/**
 * Draws Middle-earth's clouds in place of vanilla's: a fullscreen raymarch over the scene depth at half resolution,
 * its per-frame jitter averaged out by a reprojected history, then laid over the frame through a depth-aware blur.
 * Fast is a plain layer, Fancy adds detail, caps and weather, Fabulous adds valley mist and more steps.
 * -Dmiddleearth.meClouds=false keeps vanilla's clouds.
 */
@Environment(EnvType.CLIENT)
public final class MeCloudRenderer {
    public static final boolean ENABLED = Boolean.parseBoolean(System.getProperty("middleearth.meClouds", "true"));
    private static final int UBO_SIZE = 64 + 7 * 16 + 64 + 16 + 8 * 16 + 9 * 16 + 16 + 16 + 6 * 16;
    private final float[] flashes = new float[32];
    private static final double[] AHEAD = new double[SkyDrift.SIZE];
    // per layer (low, mid, high): the offset after a coming wrap (x, z) and how far its fade has gone
    private static final float[] FADE = new float[9];
    // the noise offset each layer's clouds have drifted by (low: heaps, decks, caps and mist; mid: the altocumulus
    // deck; high: cirrus), from world time alone, and the way the low wind blows here, eased over ~20 s
    private static double windOffX, windOffZ, midOffX, midOffZ, highOffX, highOffZ, windLast = -1;
    private static final double[] DRIFT = new double[SkyDrift.SIZE];
    private static final float[] LAYERS = new float[LayerWinds.SIZE];
    // no front and no change of the fair-weather cover turns the whole sky faster than this: a front coming into the
    // eight drawn or leaving them fades over it, as the cover does when the camera moves on; a teleport starts afresh
    private static final float EASE_SECONDS = 30;
    private static final it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap shownFronts = new it.unimi.dsi.fastutil.longs.Long2FloatOpenHashMap();
    private static float shownFair = -1;
    private static double easeX = Double.NaN, easeZ = Double.NaN;
    private static float windDownX = 0.94f, windDownZ = 0.34f;
    // this frame's sky rain and thunder and the seconds since the last wind step, from stepWind
    private static float stepRain, stepThunder;
    private static double stepDt;
    private static boolean hookDrawn;

    public static final RenderPipeline PIPELINE = RenderPipeline.builder()
            .withLocation(Identifier.of(MiddleEarth.MOD_ID, "pipeline/me_clouds"))
            .withVertexShader(Identifier.of(MiddleEarth.MOD_ID, "core/me_clouds"))
            .withFragmentShader(Identifier.of(MiddleEarth.MOD_ID, "core/me_clouds"))
            .withUniform("Fog", UniformType.UNIFORM_BUFFER)
            .withUniform("MeClouds", UniformType.UNIFORM_BUFFER)
            .withSampler("DepthSampler")
            .withSampler("NoiseSampler")
            .withSampler("WeatherSampler")
            .withSampler("TintSampler")
            .withSampler("ExtraSampler")
            .withSampler("TerrainSampler")
            .withSampler("ReekSampler")
            .withSampler("LodDepthSampler")
            .withSampler("WeatherSmoothSampler")
            .withSampler("TintSmoothSampler")
            .withSampler("BaseSmoothSampler")
            .withSampler("FloorSampler")
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .build();

    public static final RenderPipeline BLUR =RenderPipeline.builder()
            .withLocation(Identifier.of(MiddleEarth.MOD_ID, "pipeline/me_clouds_blur"))
            .withVertexShader(Identifier.of(MiddleEarth.MOD_ID, "core/me_clouds"))
            .withFragmentShader(Identifier.of(MiddleEarth.MOD_ID, "core/me_clouds_blur"))
            .withSampler("CloudSampler")
            .withSampler("DepthSampler")
            .withSampler("LodDepthSampler")
            .withBlend(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .build();

    // with improved transparency the clouds go into the game's own clouds layer, with a depth, so the transparency pass
    // sorts them against water instead of being laid under the water layer
    public static final RenderPipeline BLUR_LAYER = RenderPipeline.builder()
            .withLocation(Identifier.of(MiddleEarth.MOD_ID, "pipeline/me_clouds_blur_layer"))
            .withVertexShader(Identifier.of(MiddleEarth.MOD_ID, "core/me_clouds"))
            .withFragmentShader(Identifier.of(MiddleEarth.MOD_ID, "core/me_clouds_blur"))
            .withSampler("CloudSampler")
            .withSampler("DepthSampler")
            .withSampler("LodDepthSampler")
            .withBlend(BlendFunction.TRANSLUCENT_PREMULTIPLIED_ALPHA)
            .withDepthTestFunction(DepthTestFunction.LEQUAL_DEPTH_TEST)
            .withDepthWrite(true)
            .withCull(false)
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .build();

    public static final RenderPipeline RESOLVE = RenderPipeline.builder()
            .withLocation(Identifier.of(MiddleEarth.MOD_ID, "pipeline/me_clouds_resolve"))
            .withVertexShader(Identifier.of(MiddleEarth.MOD_ID, "core/me_clouds"))
            .withFragmentShader(Identifier.of(MiddleEarth.MOD_ID, "core/me_clouds_resolve"))
            .withUniform("MeResolve", UniformType.UNIFORM_BUFFER)
            .withSampler("CurrentSampler")
            .withSampler("HistorySampler")
            .withSampler("DepthSampler")
            .withDepthTestFunction(DepthTestFunction.NO_DEPTH_TEST)
            .withDepthWrite(false)
            .withCull(false)
            .withVertexFormat(VertexFormats.EMPTY, VertexFormat.DrawMode.TRIANGLES)
            .build();
    private static final int RESOLVE_UBO_SIZE = 64 * 2 + 16 * 2;
    // the three passes timed apart, inside the whole "me clouds" span
    private static final String MARCH_TIMER = "clouds march", RESOLVE_TIMER = "clouds resolve", BLUR_TIMER = "clouds blur";

    private static final Matrix4f VIEW = new Matrix4f();
    private static final Matrix4f PROJECTION = new Matrix4f();
    private static final MeCloudRenderer INSTANCE = new MeCloudRenderer();
    private float afterRain;
    private double lastSeconds;

    private final CloudNoise noise = new CloudNoise();
    private final CloudWeatherMap weather = new CloudWeatherMap();
    private final AirflowField airflow = new AirflowField();
    private MappableRingBuffer ubo;
    private com.mojang.blaze3d.textures.GpuTexture target;
    // the quarter-size march target and which pixel of each 2x2 block it marches this frame
    private com.mojang.blaze3d.textures.GpuTexture quarterTarget;
    private GpuTextureView quarterView;
    private int quarterIndex;
    private float lastYaw, lastPitch;
    private GpuTextureView targetView;
    private final com.mojang.blaze3d.textures.GpuTexture[] history = new com.mojang.blaze3d.textures.GpuTexture[2];
    private final GpuTextureView[] historyView = new GpuTextureView[2];
    private MappableRingBuffer resolveUbo;
    private final Matrix4f prevViewProj = new Matrix4f();
    private double prevX, prevY, prevZ;
    private boolean historyValid;
    private ClientWorld lastWorld;
    private int frame;
    private boolean profilesLoaded;
    private boolean late;

    private MeCloudRenderer() {
    }

    public static void captureMatrices(Matrix4f view, Matrix4f projection) {
        VIEW.set(view);
        PROJECTION.set(projection);
    }

    /** Whether Middle-earth's clouds stand in for vanilla's in this world. */
    public static boolean drawsIn(ClientWorld world) {
        return ENABLED && (CloudDebug.offMask & 32) == 0 && !MeOptions.vanillaVisuals()
                && world != null && DimensionRegistryME.isInMiddleEarth(world);
    }

    /** From vanilla's clouds call: true when it drew (or will draw once its noise is ready) and vanilla's clouds should stay off. */
    public static boolean render(CloudRenderMode mode, Vec3d camera, long time, float tickProgress) {
        hookDrawn = true;
        return INSTANCE.draw(mode, camera, time, tickProgress);
    }

    /** From after the world render, while a shader pack skips vanilla's clouds call. */
    public static void renderLate(CloudRenderMode mode, Vec3d camera, long time, float tickProgress) {
        // the clouds layer is composited by then: straight onto the frame
        INSTANCE.late = true;
        try {
            INSTANCE.draw(mode, camera, time, tickProgress);
        } finally {
            INSTANCE.late = false;
        }
    }

    /** Whether vanilla's clouds call reached us since the last ask: read once a frame, after the world render. */
    public static boolean takeHookDrawn() {
        boolean drawn = hookDrawn;
        hookDrawn = false;
        return drawn;
    }

    private java.util.concurrent.CompletableFuture<Void> profilesLoading;

    private void weatherOnly(ClientWorld world, Vec3d camera, long time, float tickProgress) {
        double seconds = (time + tickProgress) / 20.0;
        stepWind(world, camera, seconds, tickProgress);
        float[] forced = CloudDebug.forced();
        lightning(world, camera, seconds, forced != null ? forced[0] : stepRain, forced != null ? forced[1] : stepThunder);
    }

    // wind: each layer's clouds sit where SkyDrift has carried them by this world tick, the same on every client and
    // the server whatever the camera did, so the rain falls under the storms drawn. The cirrus runs faster than the
    // heaps and on its own heading. The low wind here (LayerWinds) only lines up the streets
    private static void stepWind(ClientWorld world, Vec3d camera, double seconds, float tickProgress) {
        // the vanilla (global, /weather) rain and thunder: the regional fronts come in through the Fronts uniforms
        // the global weather built up over minutes, not vanilla's 5-second switch that clouded the whole sky at once.
        // Once a tick: the rain gradient usually ticked it already this frame, but not under every fog (in water)
        LocalWeather.tick(world);
        stepRain = LocalWeather.skyRain();
        stepThunder = LocalWeather.skyThunder();
        stepDt = windLast < 0 ? 0 : Math.max(0, Math.min(1, seconds - windLast));
        windLast = seconds;
        // the clouds move against the noise offset's own drift; wrapped in double before the UBO's floats
        double tick = world.getTime() + (double) tickProgress;
        double[] d = SkyDrift.offset(tick, DRIFT);
        double[] ahead = SkyDrift.offset(tick + DriftWrap.FADE_TICKS, AHEAD);
        fadeLayer(0, SkyDrift.LOW_X, SkyDrift.LOW_Z, d, ahead);
        fadeLayer(3, SkyDrift.MID_X, SkyDrift.MID_Z, d, ahead);
        fadeLayer(6, SkyDrift.HIGH_X, SkyDrift.HIGH_Z, d, ahead);
        windOffX = DriftWrap.offset(d[SkyDrift.LOW_X]);
        windOffZ = DriftWrap.offset(d[SkyDrift.LOW_Z]);
        midOffX = DriftWrap.offset(d[SkyDrift.MID_X]);
        midOffZ = DriftWrap.offset(d[SkyDrift.MID_Z]);
        highOffX = DriftWrap.offset(d[SkyDrift.HIGH_X]);
        highOffZ = DriftWrap.offset(d[SkyDrift.HIGH_Z]);
        float[] w = LayerWinds.at(camera.x, camera.z, world.getTime(), LAYERS);
        float airSpeed = (float) Math.hypot(w[LayerWinds.LOW_X], w[LayerWinds.LOW_Z]);
        if (airSpeed > 1e-4f) {
            float ease = (float) Math.min(1, stepDt / 20.0);
            windDownX += (w[LayerWinds.LOW_X] / airSpeed - windDownX) * ease;
            windDownZ += (w[LayerWinds.LOW_Z] / airSpeed - windDownZ) * ease;
            float dl = Math.max(1e-6f, (float) Math.hypot(windDownX, windDownZ));
            windDownX /= dl;
            windDownZ /= dl;
        }
    }

    // a layer whose offset wraps before the fade's end: where each axis lands after it, and how far through the fade
    private static void fadeLayer(int at, int x, int z, double[] now, double[] ahead) {
        FADE[at] = (float) DriftWrap.afterWrap(now[x], ahead[x]);
        FADE[at + 1] = (float) DriftWrap.afterWrap(now[z], ahead[z]);
        FADE[at + 2] = (float) Math.max(DriftWrap.progress(now[x], ahead[x]), DriftWrap.progress(now[z], ahead[z]));
    }

    private void lightning(ClientWorld world, Vec3d camera, double seconds, float rain, float thunder) {
        MeLightning.update(world, camera, seconds, (float) windOffX, (float) windOffZ, Math.max(rain, LocalWeather.rain()), Math.max(thunder, LocalWeather.thunder()), flashes);
    }

    private boolean draw(CloudRenderMode mode, Vec3d camera, long time, float tickProgress) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        if (world == null) return false;
        // the biome map behind the skies is big: read on a worker, with no clouds the frame or two until it is in
        if (!profilesLoaded) {
            if (profilesLoading == null) {
                var manager = client.getResourceManager();
                profilesLoading = java.util.concurrent.CompletableFuture.runAsync(() -> SkyProfiles.load(manager));
            }
            if (!profilesLoading.isDone()) return true;
            profilesLoaded = true;
        }
        // quality from the video settings: off, fast, fancy, fabulous (valley mist and the finest steps)
        int quality = net.sevenstars.middleearth.client.settings.MeOptions.clouds();
        // no clouds (off, or stepped aside for a shader pack): the wind and the lightning still run
        if (quality == 0) {
            weatherOnly(world, camera, time, tickProgress);
            // the frames skipped meanwhile leave the history stale
            historyValid = false;
            return true;
        }
        GpuTextureView noiseView = noise.view();
        if (noiseView == null) return true;
        weather.update(camera.x, camera.z);
        if (world != lastWorld) {
            lastWorld = world;
            historyValid = false;
        }
        if (ubo == null) ubo = new MappableRingBuffer(() -> "ME cloud UBO", 130, UBO_SIZE);

        boolean fabulous = quality >= 3;
        boolean fancy = quality >= 2;
        boolean high = net.sevenstars.middleearth.client.settings.MeOptions.highClouds();
        // the history averages a few frames of jitter, so each frame marches fewer steps than a single still frame needed
        float steps = !fancy ? 32 : fabulous ? 96 : 80;
        if ((CloudDebug.offMask & 16) != 0) steps *= 0.5f;
        // as far as the far land reaches, so weather shows coming in; the weather map covers 16 km each way
        float maxDistance = Math.max(!fancy ? 6000 : 12000,
                Math.min(net.sevenstars.middleearth.client.settings.MeOptions.farViewDistance(), !fancy ? 8000 : 16000));

        double seconds = (time + tickProgress) / 20.0;
        long dayTime = world.getTimeOfDay();
        float skyAngle = SunPath.skyAngle(dayTime, tickProgress);
        float phi = skyAngle * MathHelper.TAU;
        float sunX = -MathHelper.sin(phi), sunY = MathHelper.cos(phi);
        boolean day = sunY > -0.05f;
        float lx = day ? sunX : -sunX, ly = day ? sunY : -sunY;
        float daylight = MathHelper.clamp(sunY * 3 + 0.3f, 0, 1);
        float low = 1 - MathHelper.clamp(sunY * 2.5f, 0, 1);
        float sunR = day ? 1.0f : 0.35f, sunG = day ? 0.95f - 0.35f * low : 0.42f, sunB = day ? 0.88f - 0.6f * low : 0.6f;
        float strength = day ? 0.4f + 1.1f * daylight : 0.18f;
        float ambR = MathHelper.lerp(daylight, 0.04f, 0.50f), ambG = MathHelper.lerp(daylight, 0.05f, 0.60f), ambB = MathHelper.lerp(daylight, 0.09f, 0.80f);

        stepWind(world, camera, seconds, tickProgress);
        float rainNow = stepRain, thunderNow = stepThunder;
        double dt = stepDt;
        double windX = windOffX, windZ = windOffZ;
        // where the wind blows toward: steers the streets, the plume, the Reek and the mountain airflow
        float downX = windDownX, downZ = windDownZ;
        airflow.update(weather, downX, downZ);

        float rain = rainNow, thunder = thunderNow;
        // fronts near enough to show: the nearest 8, camera-relative
        long tick = world.getTime();
        java.util.List<WeatherFronts.Front> fronts = WeatherFronts.near(camera.x, camera.z, maxDistance, tick);
        float[] forced = CloudDebug.forced();
        if (forced != null) {
            rain = forced[0];
            thunder = forced[1];
            fronts = new java.util.ArrayList<>();
        }
        fronts.sort(java.util.Comparator.comparingDouble(fr -> Math.hypot(fr.x() - camera.x, fr.z() - camera.z) - fr.radius()));
        boolean jumped = !(Math.hypot(camera.x - easeX, camera.z - easeZ) <= 1500);
        easeX = camera.x;
        easeZ = camera.z;
        fronts = forced != null ? fronts : easeFronts(fronts, dt, jumped);
        int frontCount = Math.min(8, fronts.size());
        float stormMax = 0;
        for (int f = 0; f < frontCount; f++) if (fronts.get(f).storm()) stormMax = Math.max(stormMax, fronts.get(f).strength());
        float fairNow = WeatherFronts.fair(camera.x, camera.z, tick);
        shownFair = jumped || shownFair < 0 ? fairNow : approach(shownFair, fairNow, (float) dt / EASE_SECONDS);
        float fair = forced != null ? forced[2] : shownFair;
        if (forced != null) stormMax = forced[1];
        float[][] ground = weather.terrainChannels();
        if (ground != null) {
            int ti = MathHelper.clamp((int) Math.floor((camera.x - weather.originX()) / CloudWeatherMap.TEXEL), 0, CloudWeatherMap.SIZE - 1);
            int tj = MathHelper.clamp((int) Math.floor((camera.z - weather.originZ()) / CloudWeatherMap.TEXEL), 0, CloudWeatherMap.SIZE - 1);
            CloudDebug.floorY = ground[1][tj * CloudWeatherMap.SIZE + ti] * 1024f;
            CloudDebug.base = CloudDebug.floorY + 130 + 50 - rain * 20;
            CloudDebug.top = CloudDebug.base + 150 + thunder * 760;
        }
        CloudDebug.rain = rain;
        CloudDebug.thunder = thunder;
        CloudDebug.coverage = fair;
        long day0 = Math.floorDiv(dayTime, 24000L);
        float morning = morningFactor(dayTime % 24000L);
        float mistDay = hash01(day0 * 31 + 7) < 0.55f ? 1 : 0.15f;
        // mist in the rain lingers a few minutes after it stops
        afterRain = Math.max(rain, afterRain - (float) Math.max(0, seconds - lastSeconds) / 240f);
        lastSeconds = seconds;
        float mist = fabulous ? Math.max(morning * mistDay, afterRain * 0.6f) : 0;
        float caps = fancy && high ? MathHelper.clamp(0.55f + 0.6f * (float) Math.sin(seconds / 2200.0) + rain * 0.5f, 0, 1) : 0;

        lightning(world, camera, seconds, rain, thunder);
        Matrix4f inverse = new Matrix4f(PROJECTION).mul(VIEW).invert();
        // a quarter of the pixels, in turn; a sharp turn or a cut marches them all for that frame
        float yaw = client.gameRenderer.getCamera().getYaw(), pitch = client.gameRenderer.getCamera().getPitch();
        float turn = Math.abs(MathHelper.wrapDegrees(yaw - lastYaw)) + Math.abs(pitch - lastPitch);
        lastYaw = yaw;
        lastPitch = pitch;
        boolean quarterNow = CloudDebug.quarter && historyValid && turn < 6;
        quarterIndex = (quarterIndex + 1) & 3;
        try (var mapped = RenderSystem.getDevice().createCommandEncoder().mapBuffer(ubo.getBlocking(), false, true)) {
            Std140Builder b = Std140Builder.intoBuffer(mapped.data());
            b.putMat4f(inverse)
                    .putVec4((float) camera.x, (float) camera.y, (float) camera.z, maxDistance)
                    .putVec4(weather.originX(), weather.originZ(), CloudWeatherMap.SIZE * CloudWeatherMap.TEXEL, steps)
                    .putVec4((float) windX, (float) windZ, rain, thunder)
                    .putVec4(lx, ly, 0.0f, daylight)
                    .putVec4(sunR, sunG, sunB, strength)
                    .putVec4(ambR, ambG, ambB, (float) (seconds % 100000.0))
                    .putVec4(mist, caps, fancy ? (net.sevenstars.middleearth.client.settings.MeOptions.cloudShadows() ? 1 : 0.75f) : 0, high ? 1 : 0)
                    .putMat4f(net.sevenstars.middleearth.client.lod.LodRenderer.inverseViewProjection())
                    .putVec4(net.sevenstars.middleearth.client.lod.LodRenderer.depthThisFrame() != null ? 1 : 0, downX, downZ,
                            CloudDebug.jitterFrame(frame++ & 1023) * 0.618034f % 1f);
            for (int f = 0; f < 8; f++) b.putVec4(flashes[f * 4], flashes[f * 4 + 1], flashes[f * 4 + 2], flashes[f * 4 + 3]);
            for (int f = 0; f < 8; f++) {
                if (f < frontCount) {
                    WeatherFronts.Front fr = fronts.get(f);
                    // w: strength, +2 for a storm, +4 for each step of (heading in 64ths of a turn * 2, +1 for a warm front)
                    int heading = Math.floorMod((int) Math.round(Math.atan2(fr.dirZ(), fr.dirX()) / (Math.PI * 2) * 64), 64);
                    int code = heading * 2 + (fr.kind() == WeatherFronts.Kind.WARM ? 1 : 0);
                    b.putVec4((float) (fr.x() - camera.x), (float) (fr.z() - camera.z), fr.radius(),
                            Math.min(1.99f, fr.strength()) + (fr.storm() ? 2 : 0) + 4 * code);
                } else b.putVec4(0, 0, 1, 0);
            }
            b.putVec4(fair, stormMax, forced != null ? 0 : frontCount, airflow.packedOffset(weather));
            b.putVec4(CloudDebug.solo, CloudDebug.weather, forced != null ? forced[3] : 0, CloudDebug.shaderBits());
            // Orodruin's plume: the mountain from the camera; z packs the lava's top + 1024 * the crater mouth's radius
            // (0: none), w the rim's height + the surge now (0-1)
            double vx = AshFall.doomX() - camera.x, vz = AshFall.doomZ() - camera.z;
            b.putVec4((float) vx, (float) vz, Math.hypot(vx, vz) < 40000 ? Math.max(AshFall.lavaY(), 1) + 1024 * Math.min(AshFall.mouth(), 1000) : 0,
                    AshFall.rimY() + Math.min(AshFall.surge(seconds), 0.999f));
            float[] sw = forced != null ? new float[]{rain, rain, 1, thunder, thunder, 1} : LocalWeather.sweep();
            // the marched pixel's offset inside its 2x2 block, in screen units (0 when every pixel is marched)
            int fw = Math.max(1, client.getFramebuffer().textureWidth / 3), fh = Math.max(1, client.getFramebuffer().textureHeight / 3);
            float ox = quarterNow ? ((quarterIndex & 1) - 0.5f) / fw : 0, oy = quarterNow ? ((quarterIndex >> 1) - 0.5f) / fh : 0;
            b.putVec4(sw[0], sw[1], sw[2], ox);
            b.putVec4(sw[3], sw[4], sw[5], oy);
            b.putVec4((float) midOffX, (float) midOffZ, (float) highOffX, (float) highOffZ);
            for (int l = 0; l < 3; l++) b.putVec4(FADE[l * 3], FADE[l * 3 + 1], FADE[l * 3 + 2], 0);
        }

        Framebuffer main = client.getFramebuffer();
        SamplerCache samplers = RenderSystem.getSamplerCache();
        var nearest = samplers.get(FilterMode.NEAREST);
        var repeat = samplers.get(AddressMode.REPEAT, AddressMode.REPEAT, FilterMode.LINEAR, FilterMode.LINEAR, false);
        var clamp = samplers.get(AddressMode.CLAMP_TO_EDGE, AddressMode.CLAMP_TO_EDGE, FilterMode.LINEAR, FilterMode.LINEAR, false);
        // a third of the screen each way: soft clouds hide the resolution, and the history and blur smooth it
        int w = Math.max(1, main.textureWidth / 3), h = Math.max(1, main.textureHeight / 3);
        if (target == null || target.getWidth(0) != w || target.getHeight(0) != h) {
            if (targetView != null) targetView.close();
            if (target != null) target.close();
            target = halfTexture("ME clouds", w, h);
            targetView = RenderSystem.getDevice().createTextureView(target);
            for (int i = 0; i < 2; i++) {
                if (historyView[i] != null) historyView[i].close();
                if (history[i] != null) history[i].close();
                history[i] = halfTexture("ME clouds history " + i, w, h);
                historyView[i] = RenderSystem.getDevice().createTextureView(history[i]);
            }
            historyValid = false;
        }
        int qw = (w + 1) / 2, qh = (h + 1) / 2;
        if (quarterNow && (quarterTarget == null || quarterTarget.getWidth(0) != qw || quarterTarget.getHeight(0) != qh)) {
            if (quarterView != null) quarterView.close();
            if (quarterTarget != null) quarterTarget.close();
            quarterTarget = halfTexture("ME clouds quarter", qw, qh);
            quarterView = RenderSystem.getDevice().createTextureView(quarterTarget);
        }
        com.mojang.blaze3d.textures.GpuTexture marchTex = quarterNow ? quarterTarget : target;
        GpuTextureView marchView = quarterNow ? quarterView : targetView;
        RenderSystem.getDevice().createCommandEncoder().clearColorTexture(marchTex, 0);
        GpuTextureView lodDepth = net.sevenstars.middleearth.client.lod.LodRenderer.depthThisFrame();
        PassTimer.begin(MARCH_TIMER);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
                .createRenderPass(() -> "ME clouds", marchView, OptionalInt.empty(), null, OptionalDouble.empty())) {
            pass.setPipeline(PIPELINE);
            RenderSystem.bindDefaultUniforms(pass);
            pass.setUniform("MeClouds", ubo.getBlocking());
            pass.bindTexture("DepthSampler", main.getDepthAttachmentView(), nearest);
            pass.bindTexture("NoiseSampler", noiseView, repeat);
            pass.bindTexture("WeatherSampler", weather.weatherView(), clamp);
            pass.bindTexture("TintSampler", weather.tintView(), clamp);
            pass.bindTexture("ExtraSampler", weather.extraView(), clamp);
            pass.bindTexture("TerrainSampler", weather.terrainView(), clamp);
            pass.bindTexture("ReekSampler", weather.reekView(), clamp);
            pass.bindTexture("LodDepthSampler", lodDepth != null ? lodDepth : main.getDepthAttachmentView(), nearest);
            pass.bindTexture("WeatherSmoothSampler", weather.weatherSmoothView(), clamp);
            pass.bindTexture("TintSmoothSampler", weather.tintSmoothView(), clamp);
            pass.bindTexture("BaseSmoothSampler", weather.baseSmoothView(), clamp);
            pass.bindTexture("FloorSampler", weather.floorView(), nearest);
            pass.draw(0, 3);
        } finally {
            PassTimer.end(MARCH_TIMER);
        }
        // blend this frame into the reprojected history
        int cur = frame & 1;
        Matrix4f viewProj = new Matrix4f(PROJECTION).mul(VIEW);
        if (resolveUbo == null) resolveUbo = new MappableRingBuffer(() -> "ME cloud resolve UBO", 130, RESOLVE_UBO_SIZE);
        try (var mapped = RenderSystem.getDevice().createCommandEncoder().mapBuffer(resolveUbo.getBlocking(), false, true)) {
            Std140Builder.intoBuffer(mapped.data())
                    .putMat4f(inverse)
                    .putMat4f(prevViewProj)
                    .putVec4((float) camera.x, (float) camera.y, (float) camera.z, historyValid ? 1 : 0)
                    .putVec4((float) prevX, (float) prevY, (float) prevZ, quarterNow ? 1 + quarterIndex : 0);
        }
        PassTimer.begin(RESOLVE_TIMER);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
                .createRenderPass(() -> "ME clouds resolve", historyView[cur], OptionalInt.empty(), null, OptionalDouble.empty())) {
            pass.setPipeline(RESOLVE);
            pass.setUniform("MeResolve", resolveUbo.getBlocking());
            pass.bindTexture("CurrentSampler", marchView, clamp);
            pass.bindTexture("HistorySampler", historyView[cur ^ 1], clamp);
            pass.bindTexture("DepthSampler", main.getDepthAttachmentView(), nearest);
            pass.draw(0, 3);
        } finally {
            PassTimer.end(RESOLVE_TIMER);
        }
        resolveUbo.rotate();
        prevViewProj.set(viewProj);
        prevX = camera.x;
        prevY = camera.y;
        prevZ = camera.z;
        historyValid = true;
        Framebuffer layer = late ? null : client.worldRenderer.getCloudsFramebuffer();
        PassTimer.begin(BLUR_TIMER);
        try (RenderPass pass = RenderSystem.getDevice().createCommandEncoder()
                .createRenderPass(() -> "ME clouds blur", layer != null ? layer.getColorAttachmentView() : main.getColorAttachmentView(), OptionalInt.empty(),
                        layer != null ? layer.getDepthAttachmentView() : null, OptionalDouble.empty())) {
            pass.setPipeline(layer != null ? BLUR_LAYER : BLUR);
            pass.bindTexture("CloudSampler", historyView[cur], clamp);
            pass.bindTexture("DepthSampler", main.getDepthAttachmentView(), nearest);
            pass.bindTexture("LodDepthSampler", lodDepth != null ? lodDepth : main.getDepthAttachmentView(), nearest);
            pass.draw(0, 3);
        } finally {
            PassTimer.end(BLUR_TIMER);
        }
        ubo.rotate();
        return true;
    }

    private static com.mojang.blaze3d.textures.GpuTexture halfTexture(String label, int w, int h) {
        return RenderSystem.getDevice().createTexture(() -> label, com.mojang.blaze3d.textures.GpuTexture.USAGE_RENDER_ATTACHMENT
                | com.mojang.blaze3d.textures.GpuTexture.USAGE_TEXTURE_BINDING | com.mojang.blaze3d.textures.GpuTexture.USAGE_COPY_DST,
                com.mojang.blaze3d.textures.TextureFormat.RGBA8, w, h, 1, 1);
    }

    // 1 from just before dawn to early morning, fading by mid-morning
    private static float morningFactor(long t) {
        if (t >= 22500) return (t - 22500) / 1500f;
        if (t <= 2000) return 1;
        if (t <= 4000) return 1 - (t - 2000) / 2000f;
        return 0;
    }

    private static float hash01(long n) {
        n = (n ^ (n >>> 33)) * 0xff51afd7ed558ccdL;
        n = (n ^ (n >>> 33)) * 0xc4ceb9fe1a85ec53L;
        return ((n ^ (n >>> 33)) >>> 40) / (float) (1L << 24);
    }
    // the fronts as drawn: each eased toward its strength if among the nearest eight, toward nothing if not
    private static java.util.List<WeatherFronts.Front> easeFronts(java.util.List<WeatherFronts.Front> nearestFirst, double dt, boolean jumped) {
        int n = nearestFirst.size();
        float[] prev = new float[n], target = new float[n];
        Integer[] order = new Integer[n];
        for (int i = 0; i < n; i++) {
            WeatherFronts.Front f = nearestFirst.get(i);
            target[i] = i < 8 ? f.strength() : 0;
            prev[i] = jumped ? target[i] : shownFronts.getOrDefault(f.id(), 0f);
            order[i] = i;
        }
        java.util.Arrays.sort(order, (a, b) -> prev[a] != prev[b] ? Float.compare(prev[b], prev[a]) : Integer.compare(a, b));
        shownFronts.clear();
        java.util.List<WeatherFronts.Front> drawn = new java.util.ArrayList<>(8);
        float rate = (float) dt / EASE_SECONDS;
        for (int k = 0; k < n && drawn.size() < 8; k++) {
            int i = order[k];
            float shown = approach(prev[i], target[i], rate);
            if (shown < 0.002f) continue;
            WeatherFronts.Front f = nearestFirst.get(i);
            shownFronts.put(f.id(), shown);
            drawn.add(new WeatherFronts.Front(f.id(), f.x(), f.z(), f.radius(), shown, f.kind(), f.dirX(), f.dirZ()));
        }
        return drawn;
    }

    private static float approach(float v, float to, float step) {
        return v < to ? Math.min(to, v + step) : Math.max(to, v - step);
    }
}
