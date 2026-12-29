package net.sevenstars.middleearth.client.clouds;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandManager;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.minecraft.command.CommandSource;
import net.minecraft.text.Text;

import java.util.List;

/**
 * Test levers for tuning the clouds one type at a time: /meclouds solo draws a single type, /meclouds weather forces
 * the weather the clouds see where you stand, /meclouds height prints the layer heights overhead. /meclouds skip,
 * verify and stepsview time, prove and show the skip of rays that stay under the cloud floor.
 */
public final class CloudDebug {
    public static final List<String> TYPES = List.of("all", "cumulus", "stratus", "middeck", "cirrus", "storm", "caps", "belts", "mist");
    public static final List<String> WEATHERS = List.of("auto", "clear", "fair", "cloudy", "overcast", "rain", "storm");

    // parts switched off for timing them one at a time; "steps" halves the march's step count, "vanilla" hands the sky back to vanilla's clouds as the cost to beat
    public static final List<String> PARTS = List.of("none", "shadows", "moon", "mountains", "cirrus", "steps", "vanilla", "speedups");
    public static int offMask;
    /** C: march a quarter of the pixels each frame, the history filling in the rest */
    public static boolean quarter;
    /** Rays that stay under the cloud floor are dropped unmarched; off only to time the march without it. */
    public static boolean skip = !Boolean.getBoolean("middleearth.cloudSkipOff");
    /** Marches the rays the skip would drop too, painting magenta any that found cloud. */
    public static boolean verify = Boolean.getBoolean("middleearth.cloudVerify");
    /** Paints the steps each pixel marched, blue where the skip dropped it. */
    public static boolean stepsView;
    /** A fixed jitter frame for image comparisons, so two runs sample the same points; -1 lets it move on each frame. */
    public static final int FIXED_JITTER_FRAME = Integer.getInteger("middleearth.cloudFixedJitter", -1);
    public static int solo;
    /** The /meclouds weather override; a bench run can start with one set, since its set-up commands run on the server. */
    public static int weather = Math.max(0, WEATHERS.indexOf(System.getProperty("middleearth.cloudWeather", "auto")));
    // the last heights the renderer worked out at the camera, for /meclouds height
    public static float floorY, base, top, rain, thunder, coverage;

    private CloudDebug() {
    }

    public static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, access) -> dispatcher.register(ClientCommandManager.literal("meclouds")
                .then(ClientCommandManager.literal("solo").then(ClientCommandManager.argument("type", StringArgumentType.word())
                        .suggests((c, b) -> CommandSource.suggestMatching(TYPES, b))
                        .executes(c -> {
                            int i = TYPES.indexOf(StringArgumentType.getString(c, "type"));
                            if (i < 0) { c.getSource().sendError(Text.literal("Types: " + String.join(", ", TYPES))); return 0; }
                            solo = i;
                            c.getSource().sendFeedback(Text.literal("Clouds: " + (i == 0 ? "all types" : "only " + TYPES.get(i))));
                            return 1;
                        })))
                .then(ClientCommandManager.literal("weather").then(ClientCommandManager.argument("kind", StringArgumentType.word())
                        .suggests((c, b) -> CommandSource.suggestMatching(WEATHERS, b))
                        .executes(c -> {
                            int i = WEATHERS.indexOf(StringArgumentType.getString(c, "kind"));
                            if (i < 0) { c.getSource().sendError(Text.literal("Weather: " + String.join(", ", WEATHERS))); return 0; }
                            weather = i;
                            c.getSource().sendFeedback(Text.literal("Cloud weather: " + WEATHERS.get(i)));
                            return 1;
                        })))
                .then(ClientCommandManager.literal("off").then(ClientCommandManager.argument("part", StringArgumentType.word())
                        .suggests((c, b) -> CommandSource.suggestMatching(PARTS, b))
                        .executes(c -> {
                            int i = PARTS.indexOf(StringArgumentType.getString(c, "part"));
                            if (i < 0) { c.getSource().sendError(Text.literal("Parts: " + String.join(", ", PARTS))); return 0; }
                            offMask = i == 0 ? 0 : offMask ^ (1 << (i - 1));
                            StringBuilder off = new StringBuilder();
                            for (int k = 1; k < PARTS.size(); k++) if ((offMask & (1 << (k - 1))) != 0) off.append(off.isEmpty() ? "" : ", ").append(PARTS.get(k));
                            c.getSource().sendFeedback(Text.literal("Cloud parts off: " + (off.isEmpty() ? "none" : off)));
                            return 1;
                        })))
                .then(ClientCommandManager.literal("quarter").executes(c -> {
                    quarter = !quarter;
                    c.getSource().sendFeedback(Text.literal("Clouds: " + (quarter ? "a quarter of the pixels marched each frame" : "every pixel marched each frame")));
                    return 1;
                }))
                .then(ClientCommandManager.literal("skip").executes(c -> {
                    skip = !skip;
                    c.getSource().sendFeedback(Text.literal("Clouds: " + (skip ? "rays under the cloud floor skipped" : "every ray marched")));
                    return 1;
                }))
                .then(ClientCommandManager.literal("verify").executes(c -> {
                    verify = !verify;
                    c.getSource().sendFeedback(Text.literal("Clouds: " + (verify ? "skipped rays marched, magenta where they found cloud" : "verify off")));
                    return 1;
                }))
                .then(ClientCommandManager.literal("stepsview").executes(c -> {
                    stepsView = !stepsView;
                    c.getSource().sendFeedback(Text.literal("Clouds: " + (stepsView ? "steps per pixel shown" : "steps view off")));
                    return 1;
                }))
                .then(ClientCommandManager.literal("height").executes(c -> {
                    c.getSource().sendFeedback(Text.literal(String.format(
                            "Valley floor y %.0f | main layer base y %.0f, top y %.0f | mid deck y 560-615 | cirrus y 1150-1550 | rain %.2f thunder %.2f cover %.2f",
                            floorY, base, top, rain, thunder, coverage)));
                    return 1;
                }))));
    }

    /**
     * The shader's parts-off bits: 1 sun samples, 2 moon samples, 4 mountains, 8 cirrus, 16 speed-ups off,
     * 32 verify, 64 steps view, 128 skip off.
     */
    public static int shaderBits() {
        return (offMask & 15) | ((offMask & 64) != 0 ? 16 : 0) | (verify ? 32 : 0) | (stepsView ? 64 : 0) | (skip ? 0 : 128);
    }

    /** The frame index the march's jitter uses: this frame's, or the fixed one when set. */
    public static int jitterFrame(int frame) {
        return FIXED_JITTER_FRAME >= 0 ? FIXED_JITTER_FRAME : frame;
    }

    // forced weather as rain, thunder, fair mood, cover nudge
    public static float[] forced() {
        return switch (weather) {
            case 1 -> new float[]{0, 0, 0, -0.35f};
            case 2 -> new float[]{0, 0, 0.35f, 0};
            case 3 -> new float[]{0, 0, 0.8f, 0.1f};
            case 4 -> new float[]{0, 0, 1, 0.35f};
            case 5 -> new float[]{1, 0, 1, 0.2f};
            case 6 -> new float[]{1, 1, 1, 0.2f};
            default -> null;
        };
    }
}
