package net.sevenstars.middleearth.features.generation.caves;

import com.google.gson.JsonParser;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import org.junit.jupiter.api.Test;

import java.io.File;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

// The mine codecs load cold and parse their JSON. Each cold load runs in a class loader of its own, so every class is
// initialised first in its own test whatever order the tests run in: a class-init cycle between a codec and the codecs
// of its parts fails here, not when the game starts. Only serialization classes are loaded, no game classes.
class MineLayoutCodecTest {
    private static final String CAVES = "net.sevenstars.middleearth.features.generation.caves.";
    private static final String LAYOUT = """
            {"waves": {"max": 30, "max_empty": 3, "starts_min": 8, "starts_spread": 9, "size_min": 12, "size_spread": 9, "min_pieces": 3, "jitter": 32},
             "shape": {"low_band": 2, "vertical_rise": 6, "seal_rounds": 8, "cap_rounds": 24, "rock_cells": 6, "join_max": 4},
             "salts": {"random": 5000, "target": 6100, "wave_order": 6200, "wave_starts": 6300, "wave_size": 6400, "wave_layout": 7000,
                       "attach_wave_base": 100, "end": 9000, "cap_end": 9500, "cap_plug": 9600}}""";
    private static final String HUB = """
            {"shaft_depth": 10, "tries": 3, "step": 4, "half": 4, "level_drop": 18, "level_slack": 2, "connect_tries": 16, "lead": 2, "salt": 7700}""";
    private static final String TIER = "{\"min_pieces\": 20, \"max_pieces\": 30, \"levels\": 1, \"reach\": 40, \"hub\": " + HUB + ", \"layout\": " + LAYOUT + "}";
    private static final String START = """
            {"min_weight": 0.8, "placement_roll": 256, "peaks_chance": 160, "elsewhere_chance": 64, "band_roll": 3, "delved_deep": 1, "tries": 5,
             "max_air": 0.2, "air_radius": 2, "air_height": 2, "min_pieces": 20, "target_min": 200, "target_max": 400, "salt": 4100}""";
    private static final String BRIDGES = """
            {"max_continuations": 4, "wave_bridges": 2, "continuation_size": 4, "continuation_min_pieces": 2, "max_lead": 24, "min_gap": 7, "max_gap": 23,
             "drop_depth": 4, "drop_share": 0.6, "span_short_by": 1, "span_long_by": 5, "salt": 4243, "continuation_salt": 5000}""";

    @Test
    void layoutLoadsCold() {
        coldLoad("MineLayout");
    }

    @Test
    void layoutPartLoadsCold() {
        coldLoad("MineLayout$Shape");
    }

    @Test
    void tierLoadsCold() {
        coldLoad("LongbeardMine$Tier");
    }

    @Test
    void mistyStartLoadsCold() {
        coldLoad("MistyStart");
    }

    @Test
    void mistyBridgesLoadCold() {
        coldLoad("MistyBridges");
    }

    @Test
    void mistyStartParsesToItsOldNumbers() {
        DataResult<MistyStart> start = MistyStart.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(START));
        assertTrue(start.result().isPresent(), () -> "start doesn't parse: " + start);
        assertEquals(new MistyStart(0.8f, 256, 160, 64, 3, 1, 5, 0.2f, 2, 2, 20, 200, 400, 4100), start.result().get());
    }

    @Test
    void mistyBridgesParseToTheirOldNumbers() {
        DataResult<MistyBridges> bridges = MistyBridges.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(BRIDGES));
        assertTrue(bridges.result().isPresent(), () -> "bridges don't parse: " + bridges);
        assertEquals(new MistyBridges(4, 2, 4, 2, 24, 7, 23, 4, 0.6f, 1, 5, 4243, 5000), bridges.result().get());
    }

    @Test
    void layoutParses() {
        DataResult<MineLayout> layout = MineLayout.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(LAYOUT));
        assertTrue(layout.result().isPresent(), () -> "layout doesn't parse: " + layout);
        assertEquals(new MineLayout.Shape(2, 6, 8, 24, 6, 4), layout.result().get().shape());
    }

    @Test
    void tierParses() {
        DataResult<LongbeardMine.Tier> tier = LongbeardMine.Tier.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(TIER));
        assertTrue(tier.result().isPresent(), () -> "tier doesn't parse: " + tier);
        assertEquals(30, tier.result().get().maxPieces());
        assertEquals(new LongbeardMine.Hub(10, 3, 4, 4, 18, 2, 16, 2, 7700), tier.result().get().hub());
    }

    // initialises the class first in a fresh loader over the test classpath
    private static void coldLoad(String name) {
        assertDoesNotThrow(() -> {
            try (URLClassLoader loader = new URLClassLoader(classpath(), ClassLoader.getPlatformClassLoader())) {
                Class.forName(CAVES + name, true, loader);
            }
        }, name + " fails to initialise cold");
    }

    private static URL[] classpath() throws MalformedURLException {
        List<URL> urls = new ArrayList<>();
        for (String entry : System.getProperty("java.class.path").split(File.pathSeparator)) urls.add(new File(entry).toURI().toURL());
        return urls.toArray(URL[]::new);
    }
}
