package net.sevenstars.middleearth.features.water.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import com.mojang.blaze3d.opengl.GlStateManager;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gl.GlUniform;
import net.minecraft.client.texture.GlTexture;
import com.mojang.blaze3d.textures.GpuTextureView;
import net.minecraft.client.gl.ShaderProgram;
import net.minecraft.client.render.Camera;
import net.minecraft.client.render.fog.FogData;
import net.minecraft.client.world.ClientWorld;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.attribute.EnvironmentAttributeInterpolator;
import net.minecraft.world.MoonPhase;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.sevenstars.middleearth.client.clouds.Blizzard;
import net.sevenstars.middleearth.client.clouds.LocalWeather;
import net.sevenstars.middleearth.client.render.WaterAmbience;
import net.sevenstars.middleearth.client.shadows.MeShadows;
import net.sevenstars.middleearth.client.settings.MeOptions;
import net.sevenstars.middleearth.client.settings.ShaderPacks;
import net.sevenstars.middleearth.client.sky.SunPath;
import net.sevenstars.middleearth.common.weather.Climate;
import net.sevenstars.middleearth.compat.ModCompat;
import net.sevenstars.middleearth.config.WeatherConfigME;
import net.sevenstars.middleearth.features.water.RiverFlow;
import net.sevenstars.middleearth.features.water.WaterRipples;
import org.lwjgl.opengl.GL33C;
import org.lwjgl.system.MemoryUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.nio.ByteBuffer;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * The light and sky the water surface answers to (terrain.fsh, me_water.glsl), set once a frame as the translucent
 * terrain is drawn: plain GL uniforms on the terrain program, which the game itself never sets, so with them unset
 * (0) water draws exactly as vanilla does. Also decides whether chunk meshing writes water payloads at all, and has
 * the loaded world re-meshed when that changes.
 *   MeWaterSun      xyz the direction to the sun (to the moon by night), w highlight strength
 *   MeWaterSunColor rgb the light's colour, a the Water setting (0 off, 1 low, 2 medium, 3 high)
 *   MeWaterSky      rgb the sky overhead, a the speed where rapids start
 *   MeWaterGlow     rgb the sunrise / sunset glow towards the sun, a the speed where calm reaches end
 *   MeWaterWind     xy the wind at the camera, z rain, w the day's phase (0..1)
 *   MeWaterShade    x 1 while the shadow pass's sun terms are bound on their own unit as MeWaterShadeTerms, so the
 *                   glint goes dark in shade; 0 with shadows off, when sky light alone gates it. y how many falls
 *                   MeWaterFalls holds
 *   MeWaterFalls    up to 8 falls near the camera (WaterAmbience), xyz the pool at the foot from the camera's block,
 *                   w the fall's height: the foam at the foot and the streaks down the fall both use them
 *   MeWaterRipples  the ripple tile (WaterRipples), made once and kept on its own texture unit, which Blaze3D never
 *                   binds; it lives as long as the GL context, as nothing it is made from can change
 * Render thread only, except meshing().
 */
@Environment(EnvType.CLIENT)
public final class WaterLook {
    private static final String[] NAMES = {"MeWaterSun", "MeWaterSunColor", "MeWaterSky", "MeWaterGlow", "MeWaterWind", "MeWaterShade"};
    private static final int VECTORS = NAMES.length;
    private static final String RIPPLE_SAMPLER = "MeWaterRipples", SHADE_SAMPLER = "MeWaterShadeTerms";
    private static final String FALLS = "MeWaterFalls";
    private static final int SUN = 0, SHADE = 5, RIPPLE_LOC = VECTORS, SHADE_LOC = VECTORS + 1, FALLS_LOC = VECTORS + 2;
    // the falls' feet the shader churns into whitewater, nearest first (MeWaterFalls[8])
    private static final int FEET = 8;
    private static final float[] FEET_VALUES = new float[FEET * 4];
    private static final Logger LOG = LoggerFactory.getLogger("middle-earth/water");
    // the hand-bound units the terrain programs share: the ripples and shadow terms here, the light table's bricks and rows
    private static final int FIRST_HAND_UNIT = 12, LAST_HAND_UNIT = 15;
    // past Blaze3D's tracked units (0-11) and clear of the light table's (14, 15)
    public static final int RIPPLE_UNIT = 12;
    // the shadow pass's terms, read texel by texel through our own nearest, clamped sampler object
    public static final int SHADE_UNIT = 13;
    private static final int RIPPLE_SIZE = 256;
    // the full moon's glint against the sun's, scaled by how much of its face is lit; how far rain, a built-up rain
    // cloud or a blizzard dims it, and how far a thunderstorm takes the rest
    private static final float MOON_FULL_STRENGTH = 0.35f;
    private static final float RAIN_DIM = 0.85f;
    private static final float THUNDER_DIM = 0.9f;
    private static final int MOON_PHASES = 8;
    private static final float TICKS_PER_DAY = 24000f;
    // fog.glsl's flag for the underwater fog: below the aerial haze's (-1e6), past its -1.5e6 split
    private static final float UNDERWATER_FOG_FLAG = -2.0e6f;

    private static final Map<ShaderProgram, int[]> LOCATIONS = new WeakHashMap<>();
    private static final float[] VALUES = new float[VECTORS * 4];

    private static volatile boolean meshing;
    private static boolean translucent;
    // this frame's values are worked out, so the far view's water may use them; whether it is drawing now
    private static boolean valuesReady, far;
    // whether the terrain program has our water code: a resource pack's own terrain shader would not
    private static boolean programLive = true;
    private static int appliedMeshing = -1;
    private static int rippleTexture, shadeSampler;
    private static GpuTextureView shadeTerms;

    private WaterLook() {
    }

    /** Whether chunk meshing should write water payloads (any thread). */
    public static boolean meshing() {
        return meshing;
    }

    /** The translucent terrain is about to draw: works out this frame's values. */
    public static void beginTranslucent() {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientWorld world = client.world;
        updateMeshing(client);
        translucent = world != null && quality() > 0;
        valuesReady = translucent;
        if (!translucent) return;
        Camera camera = client.gameRenderer.getCamera();
        float tickProgress = client.getRenderTickCounter().getTickProgress(false);
        fillSun(world, camera, tickProgress);
        fillSky(camera, tickProgress);
        shadeTerms = MeShadows.sunTerms();
        set(SHADE, shadeTerms != null ? 1 : 0, WaterAmbience.feet(camera.getBlockPos(), FEET_VALUES), 0, 0);
        fillWind(world, camera.getCameraPos(), tickProgress);
    }

    public static void endTranslucent() {
        translucent = false;
        shadeTerms = null;
    }

    /** Whether the translucent terrain is drawing with the water look on this frame. */
    public static boolean drawingWater() {
        return translucent;
    }

    /** The far view is about to draw: its water takes the last worked-out values (a frame old at most). */
    public static void beginFar() {
        far = valuesReady;
    }

    public static void endFar() {
        far = false;
    }

    /** Whether the far view is drawing with the water look on. */
    public static boolean drawingFar() {
        return far;
    }

    /** A far-view pass has bound its program: hands it the sun and sky (its water is drawn flat, with no ripples). */
    public static void applyFar(ShaderProgram program) {
        int[] loc = LOCATIONS.computeIfAbsent(program, WaterLook::locate);
        if (loc[1] >= 0) uploadVectors(loc);
    }

    /** A translucent pass has bound its program: hands it this frame's values. */
    public static void apply(ShaderProgram program) {
        if (!translucent) return;
        int[] loc = LOCATIONS.computeIfAbsent(program, WaterLook::locate);
        // MeWaterSunColor carries the Water setting, which every water path reads, so the compiler never drops it
        if (loc[1] < 0) {
            programLive = false;
            return;
        }
        programLive = true;
        uploadVectors(loc);
        if (loc[FALLS_LOC] >= 0) GL33C.glUniform4fv(loc[FALLS_LOC], FEET_VALUES);
        if (loc[RIPPLE_LOC] >= 0) {
            bindRipples();
            GL33C.glUniform1i(loc[RIPPLE_LOC], RIPPLE_UNIT);
        }
        if (loc[SHADE_LOC] >= 0 && shadeTerms != null && !shadeTerms.isClosed()) {
            bindShade(((GlTexture) shadeTerms.texture()).getGlId());
            GL33C.glUniform1i(loc[SHADE_LOC], SHADE_UNIT);
        }
    }

    private static void uploadVectors(int[] loc) {
        for (int i = 0; i < VECTORS; i++) {
            if (loc[i] >= 0) GL33C.glUniform4f(loc[i], VALUES[i * 4], VALUES[i * 4 + 1], VALUES[i * 4 + 2], VALUES[i * 4 + 3]);
        }
    }

    /**
     * The camera is under water and vanilla has set the water's fog: with the water look live, flags fog.glsl's
     * underwater fog, keeping vanilla's visibility as its end. Not under Iris or a shader pack, which don't read our fog.
     */
    public static void underwaterFog(FogData data) {
        if (meshing && !ModCompat.IRIS && !ShaderPacks.inUse()) data.environmentalStart = UNDERWATER_FOG_FLAG;
    }

    public static int quality() {
        return MeOptions.vanillaVisuals() || ShaderPacks.sodium() ? 0 : MeOptions.waterQuality();
    }

    // a translucent terrain program is ours when it has the water uniforms
    private static int[] locate(ShaderProgram program) {
        int[] loc = new int[VECTORS + 3];
        for (int i = 0; i < VECTORS; i++) loc[i] = GL33C.glGetUniformLocation(program.getGlRef(), NAMES[i]);
        loc[RIPPLE_LOC] = GL33C.glGetUniformLocation(program.getGlRef(), RIPPLE_SAMPLER);
        loc[SHADE_LOC] = GL33C.glGetUniformLocation(program.getGlRef(), SHADE_SAMPLER);
        loc[FALLS_LOC] = GL33C.glGetUniformLocation(program.getGlRef(), FALLS);
        if (loc[1] >= 0) checkUnits(program);
        return loc;
    }

    // Blaze3D gives a program's named samplers units 0, 1, 2 ... in order: one reaching the hand-bound units would have
    // its texture replaced by ours (or ours by it) without any GL error, so it is reported once per program
    private static void checkUnits(ShaderProgram program) {
        for (Map.Entry<String, GlUniform> e : program.getUniforms().entrySet()) {
            int unit = e.getValue() instanceof GlUniform.Sampler s ? s.samplerIndex()
                    : e.getValue() instanceof GlUniform.TexelBuffer t ? t.samplerIndex() : -1;
            if (unit >= FIRST_HAND_UNIT && unit <= LAST_HAND_UNIT) {
                LOG.warn("Sampler {} of {} is on texture unit {}, which the water look and light table bind by hand",
                        e.getKey(), program.getDebugLabel(), unit);
            }
        }
    }

    // Blaze3D's tracked unit is left at 0 and GL is switched back to 0 after, so its own state stays true
    private static void bindRipples() {
        if (rippleTexture == 0) rippleTexture = makeRipples();
        GlStateManager._activeTexture(GL33C.GL_TEXTURE0);
        GL33C.glActiveTexture(GL33C.GL_TEXTURE0 + RIPPLE_UNIT);
        GL33C.glBindTexture(GL33C.GL_TEXTURE_2D, rippleTexture);
        GL33C.glActiveTexture(GL33C.GL_TEXTURE0);
    }

    private static void bindShade(int texture) {
        if (shadeSampler == 0) {
            shadeSampler = GL33C.glGenSamplers();
            GL33C.glSamplerParameteri(shadeSampler, GL33C.GL_TEXTURE_MIN_FILTER, GL33C.GL_NEAREST);
            GL33C.glSamplerParameteri(shadeSampler, GL33C.GL_TEXTURE_MAG_FILTER, GL33C.GL_NEAREST);
            GL33C.glSamplerParameteri(shadeSampler, GL33C.GL_TEXTURE_WRAP_S, GL33C.GL_CLAMP_TO_EDGE);
            GL33C.glSamplerParameteri(shadeSampler, GL33C.GL_TEXTURE_WRAP_T, GL33C.GL_CLAMP_TO_EDGE);
        }
        GlStateManager._activeTexture(GL33C.GL_TEXTURE0);
        GL33C.glActiveTexture(GL33C.GL_TEXTURE0 + SHADE_UNIT);
        GL33C.glBindTexture(GL33C.GL_TEXTURE_2D, texture);
        GL33C.glBindSampler(SHADE_UNIT, shadeSampler);
        GL33C.glActiveTexture(GL33C.GL_TEXTURE0);
    }

    private static int makeRipples() {
        byte[] tile = WaterRipples.build(RIPPLE_SIZE, WaterRipples.SEED);
        ByteBuffer pixels = MemoryUtil.memAlloc(tile.length);
        int id = GL33C.glGenTextures();
        try {
            pixels.put(tile).flip();
            GlStateManager._glBindBuffer(GL33C.GL_PIXEL_UNPACK_BUFFER, 0);
            GlStateManager._pixelStore(GL33C.GL_UNPACK_ROW_LENGTH, 0);
            GlStateManager._pixelStore(GL33C.GL_UNPACK_SKIP_ROWS, 0);
            GlStateManager._pixelStore(GL33C.GL_UNPACK_SKIP_PIXELS, 0);
            GlStateManager._pixelStore(GL33C.GL_UNPACK_ALIGNMENT, 4);
            GlStateManager._activeTexture(GL33C.GL_TEXTURE0);
            GL33C.glActiveTexture(GL33C.GL_TEXTURE0 + RIPPLE_UNIT);
            GL33C.glBindTexture(GL33C.GL_TEXTURE_2D, id);
            GL33C.glTexParameteri(GL33C.GL_TEXTURE_2D, GL33C.GL_TEXTURE_MIN_FILTER, GL33C.GL_LINEAR_MIPMAP_LINEAR);
            GL33C.glTexParameteri(GL33C.GL_TEXTURE_2D, GL33C.GL_TEXTURE_MAG_FILTER, GL33C.GL_LINEAR);
            GL33C.glTexParameteri(GL33C.GL_TEXTURE_2D, GL33C.GL_TEXTURE_WRAP_S, GL33C.GL_REPEAT);
            GL33C.glTexParameteri(GL33C.GL_TEXTURE_2D, GL33C.GL_TEXTURE_WRAP_T, GL33C.GL_REPEAT);
            GL33C.glTexImage2D(GL33C.GL_TEXTURE_2D, 0, GL33C.GL_RGBA8, RIPPLE_SIZE, RIPPLE_SIZE, 0, GL33C.GL_RGBA, GL33C.GL_UNSIGNED_BYTE, pixels);
            GL33C.glGenerateMipmap(GL33C.GL_TEXTURE_2D);
            GL33C.glActiveTexture(GL33C.GL_TEXTURE0);
        } finally {
            MemoryUtil.memFree(pixels);
        }
        return id;
    }

    private static void updateMeshing(MinecraftClient client) {
        boolean on = programLive && RiverFlow.clientInMiddleEarth && MeOptions.waterSetting() > 0
                && !MeOptions.vanillaVisuals() && !ShaderPacks.sodium();
        meshing = on;
        int now = on ? 1 : 0;
        if (appliedMeshing == -1) appliedMeshing = now;
        if (now == appliedMeshing) return;
        appliedMeshing = now;
        WaterMeshStats.reset();
        client.execute(() -> {
            if (client.world != null) client.worldRenderer.reload();
        });
    }

    private static void fillSun(ClientWorld world, Camera camera, float tickProgress) {
        long time = world.getTimeOfDay();
        float sunX = SunPath.sunX(time, tickProgress), sunY = SunPath.sunY(time, tickProgress);
        boolean day = sunY > SunPath.NIGHT_BELOW;
        float lx = day ? sunX : -sunX, ly = day ? sunY : -sunY;
        float len = Math.max(1e-4f, MathHelper.sqrt(lx * lx + ly * ly));
        float rise = MathHelper.clamp(Math.abs(sunY) * 5f - 0.1f, 0f, 1f);
        float strength = (day ? 1f : MOON_FULL_STRENGTH * moonLit(camera, tickProgress)) * rise * weatherDim();
        set(SUN, lx / len, ly / len, 0, strength);
        // warm and low near the horizon, white overhead, silver by night
        float low = 1f - MathHelper.clamp(sunY * 2.5f, 0f, 1f);
        if (day) set(1, 1.0f, 0.93f - 0.33f * low, 0.84f - 0.56f * low, quality());
        else set(1, 0.62f, 0.70f, 0.86f, quality());
    }

    // the share of the moon's face that is lit: 1 full, 0.5 at the quarters, 0 new
    private static float moonLit(Camera camera, float tickProgress) {
        MoonPhase phase = camera.getEnvironmentAttributeInterpolator().get(EnvironmentAttributes.MOON_PHASE_VISUAL, tickProgress);
        return 0.5f + 0.5f * MathHelper.cos(phase.getIndex() * MathHelper.TAU / MOON_PHASES);
    }

    // rain, the rain cloud building overhead before it falls, a blizzard, and a thunderstorm on top
    private static float weatherDim() {
        float overcast = Math.max(LocalWeather.skyRain(), Math.max(LocalWeather.cloudRain(), Blizzard.strength()));
        return (1f - RAIN_DIM * overcast) * (1f - THUNDER_DIM * LocalWeather.skyThunder());
    }

    private static void fillSky(Camera camera, float tickProgress) {
        EnvironmentAttributeInterpolator air = camera.getEnvironmentAttributeInterpolator();
        int sky = air.get(EnvironmentAttributes.SKY_COLOR_VISUAL, tickProgress);
        int glow = air.get(EnvironmentAttributes.SUNRISE_SUNSET_COLOR_VISUAL, tickProgress);
        set(2, channel(sky, 16), channel(sky, 8), channel(sky, 0), WeatherConfigME.RAPIDS_MIN_SPEED);
        float glowStrength = channel(glow, 24);
        set(3, channel(glow, 16) * glowStrength, channel(glow, 8) * glowStrength, channel(glow, 0) * glowStrength,
                WeatherConfigME.CALM_REACH_MAX_SPEED);
    }

    private static void fillWind(ClientWorld world, Vec3d camera, float tickProgress) {
        Climate.Wind wind = Climate.wind(camera.x, camera.z, world.getTime());
        float phase = ((world.getTimeOfDay() % (long) TICKS_PER_DAY) + tickProgress) / TICKS_PER_DAY;
        set(4, wind.x(), wind.z(), LocalWeather.skyRain(), phase);
    }

    private static float channel(int argb, int shift) {
        return ((argb >>> shift) & 255) / 255f;
    }

    private static void set(int vector, float x, float y, float z, float w) {
        VALUES[vector * 4] = x;
        VALUES[vector * 4 + 1] = y;
        VALUES[vector * 4 + 2] = z;
        VALUES[vector * 4 + 3] = w;
    }
}
