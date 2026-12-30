package net.sevenstars.middleearth.features.world.standing;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Identifier;
import net.minecraft.util.StringIdentifiable;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * One faction_standing data file: how open a faction is to each race when it is your enemy. Without an entry, a race
 * the faction can take in is open and any other is closed. Sealed overrides every relation, as Wild Goblins are to all.
 */
public record FactionStanding(Identifier faction, Optional<Access> fallback, Map<Identifier, Access> races) {
    public enum Access implements StringIdentifiable {
        OPEN, CLOSED, SEALED;

        public static final Codec<Access> CODEC = StringIdentifiable.createCodec(Access::values);

        @Override
        public String asString() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    public static final Codec<FactionStanding> CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("faction").forGetter(FactionStanding::faction),
            Access.CODEC.optionalFieldOf("all_races").forGetter(FactionStanding::fallback),
            Codec.unboundedMap(Identifier.CODEC, Access.CODEC).optionalFieldOf("races", Map.of()).forGetter(FactionStanding::races)
    ).apply(i, FactionStanding::new));

    /** The set access for a race, or null to go by whether the faction takes that race in. */
    public @Nullable Access accessFor(@Nullable Identifier race) {
        Access set = race == null ? null : races.get(race);
        return set != null ? set : fallback.orElse(null);
    }
}
