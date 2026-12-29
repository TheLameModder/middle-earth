package net.sevenstars.middleearth.features.npcs.jobs;

import com.mojang.serialization.Codec;
import net.minecraft.util.StringIdentifiable;

/**
 * What a job is to its settlement. Only crafters and traders need a work site to count as working; gatherers work the
 * land, admins and duties keep the place.
 */
public enum JobKind implements StringIdentifiable {
    GATHERER("gatherer"),
    CRAFTER("crafter"),
    TRADER("trader"),
    ADMIN("admin"),
    DUTY("duty");

    public static final Codec<JobKind> CODEC = StringIdentifiable.createCodec(JobKind::values);
    private final String name;

    JobKind(String name) {
        this.name = name;
    }

    public boolean needsWorkSite() {
        return this == CRAFTER || this == TRADER;
    }

    @Override
    public String asString() {
        return name;
    }
}
