package net.sevenstars.middleearth.features.world.structure.build;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Identifier;

import java.util.List;

/**
 * A room a settlement can build after it is made: the template, the alcoves it may grow from (the fallback pieces of
 * the settlement's room jigsaws), the structures that may build it, the stage it first comes at, its key in the
 * settlement room spec (which gives its stations, stores and beds), and the processor list its pools place it with,
 * so a room built later takes the same regional stone as one placed at worldgen. Loaded from data/<namespace>/build_project/.
 */
public record BuildProject(Identifier template, List<Identifier> replaces, List<Identifier> structures, String firstStage, String room,
                           Identifier processors) {
    /** vanilla's empty processor list */
    public static final Identifier NO_PROCESSORS = Identifier.ofVanilla("empty");

    public static final Codec<BuildProject> CODEC = RecordCodecBuilder.create(i -> i.group(
            Identifier.CODEC.fieldOf("template").forGetter(BuildProject::template),
            Identifier.CODEC.listOf().fieldOf("replaces").forGetter(BuildProject::replaces),
            Identifier.CODEC.listOf().fieldOf("structures").forGetter(BuildProject::structures),
            Codec.STRING.optionalFieldOf("first_stage", "camp").forGetter(BuildProject::firstStage),
            Codec.STRING.fieldOf("room").forGetter(BuildProject::room),
            Identifier.CODEC.optionalFieldOf("processors", NO_PROCESSORS).forGetter(BuildProject::processors)
    ).apply(i, BuildProject::new));
}
