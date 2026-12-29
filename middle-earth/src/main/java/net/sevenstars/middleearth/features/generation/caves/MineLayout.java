package net.sevenstars.middleearth.features.generation.caves;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

/**
 * The numbers a dwarf mine grows by, read from its structure JSON: how many growth waves it gets and how big they are,
 * how level pieces are sealed and open ends capped, and the salts of its random sources. Every key is required, so a
 * mine's JSON states all of them.
 */
public record MineLayout(Waves waves, Shape shape, Salts salts) {
    private static final int MAX_COUNT = 1024;

    /**
     * Growth waves: at most max of them, stopping after maxEmpty in a row add nothing. Each starts layouts from
     * startsMin plus up to startsSpread - 1 open ends, each layout sizeMin plus up to sizeSpread - 1 jigsaw steps, kept
     * when it has minPieces. Up to jitter - 1 blocks of noise (a power of two) shuffle the farthest-first order.
     */
    public record Waves(int max, int maxEmpty, int startsMin, int startsSpread, int sizeMin, int sizeSpread, int minPieces, int jitter) {
    }

    /**
     * Exits within lowBand blocks of a piece's lowest exit are bottom exits, those verticalRise or more above it lead up
     * a level. Up to sealRounds and capRounds passes seal and cap. An opening caps when at least rockCells of the nine
     * cells beyond it are rock; ends up to joinMax cells apart are joined.
     */
    public record Shape(int lowBand, int verticalRise, int sealRounds, int capRounds, int rockCells, int joinMax) {
    }

    /** Salts mixed with a position. random is added to every other salt when a random source is seeded. */
    public record Salts(int random, int target, int waveOrder, int waveStarts, int waveSize, int waveLayout, int attachWaveBase,
                        int end, int capEnd, int capPlug) {
    }

    // the parts' codecs sit here, before CODEC, so the class initialises them in order and nothing reads one unset
    private static final Codec<Waves> WAVES = RecordCodecBuilder.create(instance -> instance.group(
            count("max").forGetter(Waves::max),
            count("max_empty").forGetter(Waves::maxEmpty),
            count("starts_min").forGetter(Waves::startsMin),
            positive("starts_spread").forGetter(Waves::startsSpread),
            count("size_min").forGetter(Waves::sizeMin),
            positive("size_spread").forGetter(Waves::sizeSpread),
            count("min_pieces").forGetter(Waves::minPieces),
            Codec.INT.validate(MineLayout::powerOfTwo).fieldOf("jitter").forGetter(Waves::jitter)
    ).apply(instance, Waves::new));

    private static final Codec<Shape> SHAPE = RecordCodecBuilder.create(instance -> instance.group(
            count("low_band").forGetter(Shape::lowBand),
            count("vertical_rise").forGetter(Shape::verticalRise),
            count("seal_rounds").forGetter(Shape::sealRounds),
            count("cap_rounds").forGetter(Shape::capRounds),
            Codec.intRange(0, 9).fieldOf("rock_cells").forGetter(Shape::rockCells),
            count("join_max").forGetter(Shape::joinMax)
    ).apply(instance, Shape::new));

    private static final Codec<Salts> SALTS = RecordCodecBuilder.create(instance -> instance.group(
            Codec.INT.fieldOf("random").forGetter(Salts::random),
            Codec.INT.fieldOf("target").forGetter(Salts::target),
            Codec.INT.fieldOf("wave_order").forGetter(Salts::waveOrder),
            Codec.INT.fieldOf("wave_starts").forGetter(Salts::waveStarts),
            Codec.INT.fieldOf("wave_size").forGetter(Salts::waveSize),
            Codec.INT.fieldOf("wave_layout").forGetter(Salts::waveLayout),
            Codec.INT.fieldOf("attach_wave_base").forGetter(Salts::attachWaveBase),
            Codec.INT.fieldOf("end").forGetter(Salts::end),
            Codec.INT.fieldOf("cap_end").forGetter(Salts::capEnd),
            Codec.INT.fieldOf("cap_plug").forGetter(Salts::capPlug)
    ).apply(instance, Salts::new));

    public static final Codec<MineLayout> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            WAVES.fieldOf("waves").forGetter(MineLayout::waves),
            SHAPE.fieldOf("shape").forGetter(MineLayout::shape),
            SALTS.fieldOf("salts").forGetter(MineLayout::salts)
    ).apply(instance, MineLayout::new));

    private static MapCodec<Integer> count(String name) {
        return Codec.intRange(0, MAX_COUNT).fieldOf(name);
    }

    private static MapCodec<Integer> positive(String name) {
        return Codec.intRange(1, MAX_COUNT).fieldOf(name);
    }

    private static DataResult<Integer> powerOfTwo(int value) {
        return value > 0 && Integer.bitCount(value) == 1 ? DataResult.success(value) : DataResult.error(() -> "jitter must be a power of two: " + value);
    }
}
