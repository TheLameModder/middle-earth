package net.sevenstars.middleearth.features.world.placed;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.ints.Int2ObjectMap;
import it.unimi.dsi.fastutil.ints.Int2ObjectOpenHashMap;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** One chunk's placed-block flags: per section that has any, a plane for each {@link PlacedBy}. */
public final class PlacedRecord {
    private record Saved(int y, Optional<PlacedPlane> player, Optional<PlacedPlane> settlement) {
        static final Codec<Saved> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.fieldOf("y").forGetter(Saved::y),
            PlacedPlane.CODEC.optionalFieldOf("player").forGetter(Saved::player),
            PlacedPlane.CODEC.optionalFieldOf("settlement").forGetter(Saved::settlement)
        ).apply(i, Saved::new));
    }

    public static final Codec<PlacedRecord> CODEC = Saved.CODEC.listOf().xmap(PlacedRecord::fromSaved, PlacedRecord::toSaved);

    /** Section y to its planes, indexed by {@link PlacedBy#ordinal()}; a missing plane is empty. */
    private final Int2ObjectMap<PlacedPlane[]> sections = new Int2ObjectOpenHashMap<>();

    public boolean get(PlacedBy by, int sectionY, int index) {
        PlacedPlane[] planes = sections.get(sectionY);
        PlacedPlane plane = planes == null ? null : planes[by.ordinal()];
        return plane != null && plane.get(index);
    }

    /** True if the flag changed. */
    public boolean set(PlacedBy by, int sectionY, int index) {
        PlacedPlane[] planes = sections.get(sectionY);
        if (planes == null) sections.put(sectionY, planes = new PlacedPlane[PlacedBy.VALUES.length]);
        PlacedPlane plane = planes[by.ordinal()];
        if (plane == null) plane = planes[by.ordinal()] = new PlacedPlane();
        return plane.set(index);
    }

    /** True if the flag changed. Drops planes and sections that end up empty. */
    public boolean clear(PlacedBy by, int sectionY, int index) {
        PlacedPlane[] planes = sections.get(sectionY);
        PlacedPlane plane = planes == null ? null : planes[by.ordinal()];
        if (plane == null || !plane.clear(index)) return false;
        if (plane.isEmpty()) {
            planes[by.ordinal()] = null;
            if (allEmpty(planes)) sections.remove(sectionY);
        }
        return true;
    }

    public boolean isEmpty() {
        return sections.isEmpty();
    }

    private static boolean allEmpty(PlacedPlane[] planes) {
        for (PlacedPlane plane : planes) if (plane != null) return false;
        return true;
    }

    private static PlacedRecord fromSaved(List<Saved> saved) {
        PlacedRecord record = new PlacedRecord();
        for (Saved section : saved) {
            PlacedPlane[] planes = new PlacedPlane[PlacedBy.VALUES.length];
            planes[PlacedBy.PLAYER.ordinal()] = section.player().filter(p -> !p.isEmpty()).orElse(null);
            planes[PlacedBy.SETTLEMENT.ordinal()] = section.settlement().filter(p -> !p.isEmpty()).orElse(null);
            if (!allEmpty(planes)) record.sections.put(section.y(), planes);
        }
        return record;
    }

    private List<Saved> toSaved() {
        List<Saved> out = new ArrayList<>(sections.size());
        for (Int2ObjectMap.Entry<PlacedPlane[]> e : sections.int2ObjectEntrySet()) {
            PlacedPlane[] planes = e.getValue();
            out.add(new Saved(e.getIntKey(), Optional.ofNullable(planes[PlacedBy.PLAYER.ordinal()]),
                Optional.ofNullable(planes[PlacedBy.SETTLEMENT.ordinal()])));
        }
        return out;
    }
}
