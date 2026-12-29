package net.sevenstars.middleearth.common.weather;

import net.minecraft.util.math.ColorHelper;
import net.minecraft.util.math.MathHelper;

/**
 * How the weather closes the fog in at the camera: a sandstorm's or a haboob's dust, and a blizzard's snow. Each gives
 * a target the fog eases toward by a weight; when both are about only the one that leaves the shorter view is used, so
 * two partial fogs never stack into one thicker than either. Pure, so it holds on either side.
 */
public final class WeatherFog {
    /** the view in light dust, before a storm builds */
    public static final float DUST_CLEAR = 40;
    /** the view at the heart of a full sandstorm and a full haboob */
    public static final float SANDSTORM_END = 22, HABOOB_END = 16;
    /** the closest any dust brings the view, gusts and all */
    public static final float DUST_FLOOR = 16;
    private static final float GUST_SWING = 0.2f;
    private static final float BLIZZARD_NEAR = 16, BLIZZARD_GUST_RANGE = 14;
    private static final int SANDSTORM_TINT = 0xC8A070, HABOOB_TINT = 0x8E5A3A;
    private static final float TINT_BRIGHTNESS = 1.05f;

    private WeatherFog() {
    }

    /** 0..1, how far the fog has moved to the dust's view, from the storm's strength at the camera */
    public static float dustWeight(float sand, float haboob) {
        return smooth(0.05f, 0.3f, Math.max(sand, haboob));
    }

    /** The dust's view in blocks: the denser kind leads; gusts (0..1) open and close it a little. */
    public static float dustEnd(float sand, float haboob, float gust) {
        boolean haboobLeads = haboob >= sand;
        float t = smooth(0.3f, 1, haboobLeads ? haboob : sand);
        float full = haboobLeads ? HABOOB_END : SANDSTORM_END;
        float end = DUST_CLEAR + (full - DUST_CLEAR) * t;
        return Math.max(DUST_FLOOR, end * (1 - GUST_SWING / 2 + GUST_SWING * gust));
    }

    /** 0..1, how far the fog has moved to the blizzard's view */
    public static float blizzardWeight(float strength) {
        return strength <= 0.01f ? 0 : strength * strength * (3 - 2 * strength);
    }

    /** the blizzard's view in blocks, its gusts (0..1) opening it */
    public static float blizzardEnd(float gust) {
        return BLIZZARD_NEAR + BLIZZARD_GUST_RANGE * (1 - gust);
    }

    /** the fog's end once it has moved by {@code weight} toward {@code target}; never further than it was */
    public static float end(float end, float weight, float target) {
        return MathHelper.lerp(weight, end, Math.min(target, end));
    }

    /** the fog's start once it has moved by {@code weight}: it closes in to the eye */
    public static float start(float start, float weight) {
        return MathHelper.lerp(weight, start, 0);
    }

    /** Whether the dust leaves the shorter view of the two, each worked out from the same fog end. */
    public static boolean dustLeads(float end, float dustWeight, float dustEnd, float blizzardWeight, float blizzardEnd) {
        return end(end, dustWeight, dustEnd) < end(end, blizzardWeight, blizzardEnd);
    }

    /** The fog colour tinted toward the dust by {@code weight}, kept as bright as it was so a night storm stays dark. */
    public static int dustColour(int colour, boolean haboob, float weight) {
        int tint = haboob ? HABOOB_TINT : SANDSTORM_TINT;
        float lum = luminance(colour), tintLum = Math.max(1e-3f, luminance(tint));
        float scale = lum * TINT_BRIGHTNESS / tintLum;
        int r = Math.min(255, Math.round(ColorHelper.getRed(tint) * scale));
        int g = Math.min(255, Math.round(ColorHelper.getGreen(tint) * scale));
        int b = Math.min(255, Math.round(ColorHelper.getBlue(tint) * scale));
        return ColorHelper.lerp(Math.min(1, weight * 1.1f), colour, ColorHelper.getArgb(ColorHelper.getAlpha(colour), r, g, b));
    }

    private static float luminance(int c) {
        return (0.3f * ColorHelper.getRed(c) + 0.59f * ColorHelper.getGreen(c) + 0.11f * ColorHelper.getBlue(c)) / 255f;
    }

    private static float smooth(float e0, float e1, float x) {
        float t = MathHelper.clamp((x - e0) / (e1 - e0), 0, 1);
        return t * t * (3 - 2 * t);
    }
}
