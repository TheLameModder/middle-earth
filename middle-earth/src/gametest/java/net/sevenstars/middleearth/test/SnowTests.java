package net.sevenstars.middleearth.test;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.test.TestContext;
import net.minecraft.world.biome.Biome;
import net.sevenstars.middleearth.common.weather.Climate;
import net.sevenstars.middleearth.common.weather.ClimateData;
import net.sevenstars.middleearth.common.weather.WeatherSetup;
import net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME;
import net.sevenstars.middleearth.features.generation.chunkgen.Snowline;
import net.sevenstars.middleearth.features.generation.placement.SitedSpread;
import net.sevenstars.middleearth.features.generation.worldfeatures.snow.SnowCoverPlacementModifier;

/** The snow line: cover only grows with height, patchy snow starts below lasting snow, the snow correction reaches
 * the snow readers on the corrected ranges and nowhere else, and the snow_cover placement reads back as written. */
public class SnowTests {
    private static final int CARADHRAS_X = SitedSpread.scaled(48464), CARADHRAS_Z = SitedSpread.scaled(35970);
    private static final int LOW_Y = 63, HIGH_Y = 900;

    @GameTest
    public void coverOnlyGrowsWithHeight(TestContext context) {
        RegistryKey<Biome> key = BiomeKeyRegistryME.MISTY_MOUNTAINS;
        int patchy = Integer.MAX_VALUE, lasting = Integer.MAX_VALUE;
        for (int y = LOW_Y; y <= HIGH_Y; y++) {
            boolean p = Snowline.patchy(key, CARADHRAS_X, CARADHRAS_Z, y), l = Snowline.lasting(key, CARADHRAS_X, CARADHRAS_Z, y);
            context.assertTrue(!l || p, "lasting snow without patchy snow at y " + y);
            if (p) patchy = Math.min(patchy, y);
            else context.assertTrue(patchy == Integer.MAX_VALUE, "snow gave out at y " + y + " above patchy snow from y " + patchy);
            if (l) lasting = Math.min(lasting, y);
            else context.assertTrue(lasting == Integer.MAX_VALUE, "lasting snow gave out at y " + y);
        }
        context.assertTrue(lasting != Integer.MAX_VALUE, "Caradhras has no lasting snow below y " + HIGH_Y);
        context.assertTrue(patchy < lasting, "patchy snow does not start below the lasting line");
        context.complete();
    }

    @GameTest
    public void snowCorrectionOnlyOnItsRanges(TestContext context) {
        Registry<Biome> biomes = context.getWorld().getRegistryManager().getOrThrow(RegistryKeys.BIOME);
        biomes.streamEntries().forEach(e -> {
            RegistryKey<Biome> key = e.registryKey();
            context.assertTrue(WeatherSetup.SNOW_CORRECTED.contains(e.value()) == ClimateData.of(key).snowCorrected(),
                    "the snow-corrected set disagrees with the climate data for " + key.getValue());
        });
        Biome shire = biomes.getValueOrThrow(BiomeKeyRegistryME.SHIRE);
        context.assertTrue(!ClimateData.of(BiomeKeyRegistryME.SHIRE).snowCorrected(), "the Shire has its own snow line");
        context.assertTrue(Climate.snowMean(CARADHRAS_X, 300, CARADHRAS_Z, shire) == Climate.mean(CARADHRAS_X, 300, CARADHRAS_Z),
                "snow on an uncorrected biome reads other than the plain mean");
        context.complete();
    }

    @GameTest
    public void snowCoverPlacementReadsBack(TestContext context) {
        for (SnowCoverPlacementModifier.Cover cover : SnowCoverPlacementModifier.Cover.values()) {
            var written = SnowCoverPlacementModifier.CODEC.codec().encodeStart(JsonOps.INSTANCE, new SnowCoverPlacementModifier(cover)).getOrThrow();
            context.assertTrue(written.equals(JsonParser.parseString("{\"min\":\"" + cover.asString() + "\"}")), "snow_cover wrote " + written);
            var read = SnowCoverPlacementModifier.CODEC.codec().parse(JsonOps.INSTANCE, written).getOrThrow();
            context.assertTrue(SnowCoverPlacementModifier.CODEC.codec().encodeStart(JsonOps.INSTANCE, read).getOrThrow().equals(written), "snow_cover did not read back");
        }
        context.complete();
    }
}
