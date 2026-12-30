package net.sevenstars.middleearth.features.world.standing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Identifier;

import java.util.Locale;

/**
 * The starting table as data (standing_rules/default): for each kind of faction an NPC can be toward you, where your
 * standing starts, how gains are multiplied, and the highest tier you can reach.
 */
public record StandingRules(Row own, Row ally, Row friendly, Row neutral, Row enemyOpen, Row enemyClosed, Row sealed) {
    public enum Kind { OWN, ALLY, FRIENDLY, NEUTRAL, ENEMY_OPEN, ENEMY_CLOSED, SEALED }

    /** gain 0 means gains are ignored. */
    public record Row(int start, double gain, StandingTier highest) {
        static final Codec<Row> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(StandingTier.MIN, StandingTier.MAX).fieldOf("start").forGetter(Row::start),
                Codec.doubleRange(0, 10).fieldOf("gain").forGetter(Row::gain),
                TIER_CODEC.fieldOf("highest").forGetter(Row::highest)
        ).apply(i, Row::new));

        public int ceiling() {
            return highest.highest();
        }
    }

    static final Codec<StandingTier> TIER_CODEC = Codec.STRING.comapFlatMap(StandingRules::parseTier,
            tier -> tier.name().toLowerCase(Locale.ROOT));

    public static final Identifier DEFAULT_ID = Identifier.of("middle-earth", "default");

    public static final StandingRules DEFAULT = new StandingRules(
            new Row(500, 1.5, StandingTier.SWORN),
            new Row(400, 1.25, StandingTier.SWORN),
            new Row(300, 1.1, StandingTier.TRUSTED),
            new Row(0, 1.0, StandingTier.TRUSTED),
            new Row(-1125, 0.5, StandingTier.FRIENDLY),
            new Row(-1125, 0.25, StandingTier.WARY),
            new Row(-2000, 0, StandingTier.HATED));

    public static final Codec<StandingRules> CODEC = RecordCodecBuilder.create(i -> i.group(
            Row.CODEC.optionalFieldOf("own", DEFAULT.own).forGetter(StandingRules::own),
            Row.CODEC.optionalFieldOf("ally", DEFAULT.ally).forGetter(StandingRules::ally),
            Row.CODEC.optionalFieldOf("friendly", DEFAULT.friendly).forGetter(StandingRules::friendly),
            Row.CODEC.optionalFieldOf("neutral", DEFAULT.neutral).forGetter(StandingRules::neutral),
            Row.CODEC.optionalFieldOf("enemy_open", DEFAULT.enemyOpen).forGetter(StandingRules::enemyOpen),
            Row.CODEC.optionalFieldOf("enemy_closed", DEFAULT.enemyClosed).forGetter(StandingRules::enemyClosed),
            Row.CODEC.optionalFieldOf("sealed", DEFAULT.sealed).forGetter(StandingRules::sealed)
    ).apply(i, StandingRules::new));

    public Row row(Kind kind) {
        return switch (kind) {
            case OWN -> own;
            case ALLY -> ally;
            case FRIENDLY -> friendly;
            case NEUTRAL -> neutral;
            case ENEMY_OPEN -> enemyOpen;
            case ENEMY_CLOSED -> enemyClosed;
            case SEALED -> sealed;
        };
    }

    private static DataResult<StandingTier> parseTier(String name) {
        for (StandingTier tier : StandingTier.values()) {
            if (tier.name().equalsIgnoreCase(name))
                return DataResult.success(tier);
        }
        return DataResult.error(() -> "Unknown standing tier " + name);
    }
}
