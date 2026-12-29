package net.sevenstars.middleearth.features.world.settlement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Identifier;
import net.minecraft.util.StringIdentifiable;
import net.minecraft.util.math.BlockPos;

import java.util.Locale;
import java.util.Optional;

/**
 * Something a blocked worker is waiting for: a kind, the goods (an item or item tag id; none for storage and rooms),
 * how many are still wanted, the place it is for and who posted it. Posts with the same kind, goods and place merge.
 */
public record Demand(Kind kind, Optional<Identifier> goods, int amount, BlockPos place, String poster, long posted, long refreshed) {
    public static final Codec<Demand> CODEC = RecordCodecBuilder.create(i -> i.group(
            Kind.CODEC.fieldOf("kind").forGetter(Demand::kind),
            Identifier.CODEC.optionalFieldOf("goods").forGetter(Demand::goods),
            Codec.INT.fieldOf("amount").forGetter(Demand::amount),
            BlockPos.CODEC.fieldOf("place").forGetter(Demand::place),
            Codec.STRING.fieldOf("poster").forGetter(Demand::poster),
            Codec.LONG.fieldOf("posted").forGetter(Demand::posted),
            Codec.LONG.fieldOf("refreshed").forGetter(Demand::refreshed)
    ).apply(i, Demand::new));

    public boolean sameAs(Kind kind, Optional<Identifier> goods, BlockPos place) {
        return this.kind == kind && this.goods.equals(goods) && this.place.equals(place);
    }

    /** In the default priority order, highest first; demand_kinds in settlement_rules sets the real order. */
    public enum Kind implements StringIdentifiable {
        FOOD, TOOL, FUEL, STORAGE, LIGHT, TIMBER, INPUT, BUILDING_BLOCKS, REPAIR, ROOM;

        public static final Codec<Kind> CODEC = StringIdentifiable.createCodec(Kind::values);

        @Override
        public String asString() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
