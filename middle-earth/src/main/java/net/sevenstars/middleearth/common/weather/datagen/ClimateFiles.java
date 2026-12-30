package net.sevenstars.middleearth.common.weather.datagen;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.registry.RegistryKey;
import net.minecraft.world.biome.Biome;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The shapes of the climate, latitude, wind and pressure files that ClimateData and WindData read, for writing them at
 * datagen. Every field a file leaves out is left out here too, so the readers' own fallbacks still apply.
 */
public final class ClimateFiles {
    private ClimateFiles() {
    }

    /** a radius in blocks: one number for a circle, or x and z for an ellipse */
    public static final Codec<Either<Double, List<Double>>> RADIUS = Codec.either(Codec.DOUBLE, Codec.DOUBLE.listOf());

    /** a range's snow line raised by the relief at each z, blending into a fixed line to the north */
    public record SnowLift(List<Double> z, List<Double> blocks, double northSnowLine, List<Double> northBlendZ) {
        public static final Codec<SnowLift> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.listOf().fieldOf("z").forGetter(SnowLift::z),
                Codec.DOUBLE.listOf().fieldOf("blocks").forGetter(SnowLift::blocks),
                Codec.DOUBLE.fieldOf("north_snow_line").forGetter(SnowLift::northSnowLine),
                Codec.DOUBLE.listOf().fieldOf("north_blend_z").forGetter(SnowLift::northBlendZ)
        ).apply(i, SnowLift::new));
    }

    /** one climate file: the biomes (ids, or #tags in a datapack) and the fields it sets for them */
    public record Climate(List<String> biomes, Optional<Double> temperatureOffset, Optional<Double> dayNightSwing, Optional<Double> seaAir,
                          Optional<Boolean> ashLand, Optional<Boolean> neverFreezes, Optional<Boolean> sea, Optional<Boolean> desert,
                          Optional<Boolean> dustStorms, Optional<Double> snowLine, Optional<SnowLift> snowLift) {
        public static final Codec<Climate> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.listOf().fieldOf("biomes").forGetter(Climate::biomes),
                Codec.DOUBLE.optionalFieldOf("temperature_offset").forGetter(Climate::temperatureOffset),
                Codec.DOUBLE.optionalFieldOf("day_night_swing").forGetter(Climate::dayNightSwing),
                Codec.DOUBLE.optionalFieldOf("sea_air").forGetter(Climate::seaAir),
                Codec.BOOL.optionalFieldOf("ash_land").forGetter(Climate::ashLand),
                Codec.BOOL.optionalFieldOf("never_freezes").forGetter(Climate::neverFreezes),
                Codec.BOOL.optionalFieldOf("sea").forGetter(Climate::sea),
                Codec.BOOL.optionalFieldOf("desert").forGetter(Climate::desert),
                Codec.BOOL.optionalFieldOf("dust_storms").forGetter(Climate::dustStorms),
                Codec.DOUBLE.optionalFieldOf("snow_line").forGetter(Climate::snowLine),
                SnowLift.CODEC.optionalFieldOf("snow_lift").forGetter(Climate::snowLift)
        ).apply(i, Climate::new));

        /** a file for these biomes that sets no fields yet */
        @SafeVarargs
        public static Climate of(RegistryKey<Biome>... biomes) {
            return new Climate(Arrays.stream(biomes).map(key -> key.getValue().toString()).toList(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                    Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
        }

        public Climate temperature(double offset, double swing) {
            return new Climate(biomes, Optional.of(offset), Optional.of(swing), seaAir, ashLand, neverFreezes, sea, desert, dustStorms,
                    snowLine, snowLift);
        }

        public Climate withSeaAir(double value) {
            return new Climate(biomes, temperatureOffset, dayNightSwing, Optional.of(value), ashLand, neverFreezes, sea, desert, dustStorms,
                    snowLine, snowLift);
        }

        public Climate withAshLand() {
            return new Climate(biomes, temperatureOffset, dayNightSwing, seaAir, Optional.of(true), neverFreezes, sea, desert, dustStorms,
                    snowLine, snowLift);
        }

        public Climate withNeverFreezes() {
            return new Climate(biomes, temperatureOffset, dayNightSwing, seaAir, ashLand, Optional.of(true), sea, desert, dustStorms,
                    snowLine, snowLift);
        }

        public Climate withSea() {
            return new Climate(biomes, temperatureOffset, dayNightSwing, seaAir, ashLand, neverFreezes, Optional.of(true), desert, dustStorms,
                    snowLine, snowLift);
        }

        public Climate withDesert() {
            return new Climate(biomes, temperatureOffset, dayNightSwing, seaAir, ashLand, neverFreezes, sea, Optional.of(true), dustStorms,
                    snowLine, snowLift);
        }

        public Climate withDustStorms() {
            return new Climate(biomes, temperatureOffset, dayNightSwing, seaAir, ashLand, neverFreezes, sea, desert, Optional.of(true),
                    snowLine, snowLift);
        }

        public Climate withSnowLine(double y) {
            return new Climate(biomes, temperatureOffset, dayNightSwing, seaAir, ashLand, neverFreezes, sea, desert, dustStorms,
                    Optional.of(y), snowLift);
        }

        public Climate withSnowLift(SnowLift lift) {
            return new Climate(biomes, temperatureOffset, dayNightSwing, seaAir, ashLand, neverFreezes, sea, desert, dustStorms,
                    snowLine, Optional.of(lift));
        }
    }

    /** the sea-level mean temperature against z, and where winters turn milder toward the south */
    public record Latitude(List<Double> z, List<Double> temperature, double mildWintersFromZ, double mildWintersToZ) {
        public static final Codec<Latitude> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.DOUBLE.listOf().fieldOf("z").forGetter(Latitude::z),
                Codec.DOUBLE.listOf().fieldOf("temperature").forGetter(Latitude::temperature),
                Codec.DOUBLE.fieldOf("mild_winters_from_z").forGetter(Latitude::mildWintersFromZ),
                Codec.DOUBLE.fieldOf("mild_winters_to_z").forGetter(Latitude::mildWintersToZ)
        ).apply(i, Latitude::new));
    }

    /** a wind zone or pressure pattern's centre, radius and the width it blends out over; written flat into its file */
    public record Area(double x, double z, Either<Double, List<Double>> radius, Optional<Double> blend) {
        public static Area circle(double x, double z, double radius, double blend) {
            return new Area(x, z, Either.left(radius), Optional.of(blend));
        }

        public static Area circle(double x, double z, double radius) {
            return new Area(x, z, Either.left(radius), Optional.empty());
        }

        public static Area ellipse(double x, double z, double radiusX, double radiusZ, double blend) {
            return new Area(x, z, Either.right(List.of(radiusX, radiusZ)), Optional.of(blend));
        }
    }

    /** one wind file: the default wind (no area), or a zone where the wind blows from a bearing */
    public record Wind(Optional<Boolean> isDefault, Optional<Double> x, Optional<Double> z, Optional<Either<Double, List<Double>>> radius,
                       Optional<Double> blend, double from, double variability, double strength, Optional<Double> seasonShift) {
        public static final Codec<Wind> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.BOOL.optionalFieldOf("default").forGetter(Wind::isDefault),
                Codec.DOUBLE.optionalFieldOf("x").forGetter(Wind::x),
                Codec.DOUBLE.optionalFieldOf("z").forGetter(Wind::z),
                RADIUS.optionalFieldOf("radius").forGetter(Wind::radius),
                Codec.DOUBLE.optionalFieldOf("blend").forGetter(Wind::blend),
                Codec.DOUBLE.fieldOf("from").forGetter(Wind::from),
                Codec.DOUBLE.fieldOf("variability").forGetter(Wind::variability),
                Codec.DOUBLE.fieldOf("strength").forGetter(Wind::strength),
                Codec.DOUBLE.optionalFieldOf("season_shift").forGetter(Wind::seasonShift)
        ).apply(i, Wind::new));

        public static Wind everywhere(double from, double variability, double strength) {
            return new Wind(Optional.of(true), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), from, variability,
                    strength, Optional.empty());
        }

        public static Wind zone(Area area, double from, double variability, double strength, double seasonShift) {
            return new Wind(Optional.empty(), Optional.of(area.x()), Optional.of(area.z()), Optional.of(area.radius()), area.blend(), from,
                    variability, strength, Optional.of(seasonShift));
        }
    }

    /**
     * one pressure file: the default highs or lows (no area), or a pattern of the given type over an area, steady or
     * moving along trackFrom at speed
     */
    public record Pressure(String type, Optional<Boolean> isDefault, Optional<Boolean> steady, Optional<Double> x, Optional<Double> z,
                           Optional<Either<Double, List<Double>>> radius, Optional<Double> blend, Optional<Double> rate,
                           Optional<Double> trackFrom, Optional<Double> speed, Optional<Double> size, Optional<Double> depth,
                           Optional<Double> seasonShift) {
        public static final Codec<Pressure> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("type").forGetter(Pressure::type),
                Codec.BOOL.optionalFieldOf("default").forGetter(Pressure::isDefault),
                Codec.BOOL.optionalFieldOf("steady").forGetter(Pressure::steady),
                Codec.DOUBLE.optionalFieldOf("x").forGetter(Pressure::x),
                Codec.DOUBLE.optionalFieldOf("z").forGetter(Pressure::z),
                RADIUS.optionalFieldOf("radius").forGetter(Pressure::radius),
                Codec.DOUBLE.optionalFieldOf("blend").forGetter(Pressure::blend),
                Codec.DOUBLE.optionalFieldOf("rate").forGetter(Pressure::rate),
                Codec.DOUBLE.optionalFieldOf("track_from").forGetter(Pressure::trackFrom),
                Codec.DOUBLE.optionalFieldOf("speed").forGetter(Pressure::speed),
                Codec.DOUBLE.optionalFieldOf("size").forGetter(Pressure::size),
                Codec.DOUBLE.optionalFieldOf("depth").forGetter(Pressure::depth),
                Codec.DOUBLE.optionalFieldOf("season_shift").forGetter(Pressure::seasonShift)
        ).apply(i, Pressure::new));

        public static Pressure everywhere(String type) {
            return new Pressure(type, Optional.of(true), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                    Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty());
        }

        /** a pattern that stays put over its area */
        public static Pressure steady(String type, Area area, double depth, double seasonShift) {
            return new Pressure(type, Optional.empty(), Optional.of(true), Optional.of(area.x()), Optional.of(area.z()), Optional.of(area.radius()),
                    area.blend(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.of(depth), Optional.of(seasonShift));
        }

        /** a pattern that forms over its area at rate and moves off from trackFrom at speed */
        public static Pressure moving(String type, Area area, double rate, double trackFrom, double speed, double size, double depth,
                                      double seasonShift) {
            return new Pressure(type, Optional.empty(), Optional.empty(), Optional.of(area.x()), Optional.of(area.z()), Optional.of(area.radius()),
                    area.blend(), Optional.of(rate), Optional.of(trackFrom), Optional.of(speed), Optional.of(size), Optional.of(depth),
                    Optional.of(seasonShift));
        }
    }
}
