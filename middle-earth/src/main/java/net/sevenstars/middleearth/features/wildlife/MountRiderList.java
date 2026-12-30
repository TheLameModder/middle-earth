package net.sevenstars.middleearth.features.wildlife;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.sevenstars.middleearth.resources.datas.common.RaceType;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** One mount_riders file: the peoples allowed on a mount, as lower-case RaceType names. */
public record MountRiderList(List<String> races) {
    public static final Codec<MountRiderList> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.listOf().fieldOf("races").forGetter(MountRiderList::races)
    ).apply(i, MountRiderList::new));

    public static MountRiderList of(RaceType... races) {
        return new MountRiderList(Arrays.stream(races).map(race -> race.name().toLowerCase(Locale.ROOT)).toList());
    }

    /** The named races that exist, once each in RaceType order; NONE is never a rider. */
    public List<RaceType> known() {
        Set<RaceType> known = EnumSet.noneOf(RaceType.class);
        for (String name : races) {
            RaceType race = named(name);
            if (race != null)
                known.add(race);
        }
        return List.copyOf(known);
    }

    /** The names that match no race, for the loader's warnings. */
    public List<String> unknown() {
        List<String> unknown = new ArrayList<>();
        for (String name : races)
            if (named(name) == null)
                unknown.add(name);
        return unknown;
    }

    private static RaceType named(String name) {
        try {
            RaceType race = RaceType.valueOf(name.toUpperCase(Locale.ROOT));
            return race == RaceType.NONE ? null : race;
        } catch (IllegalArgumentException unknown) {
            return null;
        }
    }
}
