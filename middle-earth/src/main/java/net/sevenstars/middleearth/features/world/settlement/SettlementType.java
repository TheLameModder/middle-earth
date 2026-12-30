package net.sevenstars.middleearth.features.world.settlement;

import com.mojang.datafixers.util.Either;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Identifier;
import net.minecraft.util.StringIdentifiable;
import net.minecraft.util.math.random.Random;
import net.sevenstars.middleearth.features.npcs.jobs.NpcTier;

import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Which structures make a faction's settlements or outposts, with their stage names, steward title and names.
 * Hand-made names come first; once used up, names are joined from a start and an end in name_parts.
 * A generated settlement starts at the highest stage its beds reach in stage_beds (at least its structure's entry in
 * structure_stages), and staffing lists the jobs each stage needs, each as a count or as {count, tiers, herd} where tiers
 * are the Novice to Master odds. tier_caps holds a job below Master; needs are the least a stage uses of each good
 * (item tag to amount) a day, and needs_per_head what each resident adds, so a settlement's need follows who lives
 * there. outputs points a job at its own job_output entry, as the Longbeard brewer's brewer_longbeard.
 */
public record SettlementType(Identifier faction, Kind kind, List<Identifier> structures, List<String> stages,
                             Optional<String> steward, List<String> names, NameParts nameParts, Map<String, Integer> defaultResidents,
                             List<Integer> stageBeds, Map<Identifier, Integer> structureStages, List<Map<String, Staff>> staffing,
                             Map<String, NpcTier> tierCaps, List<Map<Identifier, Integer>> needs,
                             Map<String, String> outputs, Map<Identifier, Double> needsPerHead) {
    public static final int STAGES = 5;
    // A share that works out whole stays whole: 15 residents at 0.2 a head need 3, not 4
    private static final double WHOLE_SHARE = 1e-9;

    public static final Codec<SettlementType> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Identifier.CODEC.fieldOf("faction").forGetter(SettlementType::faction),
            Kind.CODEC.optionalFieldOf("kind", Kind.SETTLEMENT).forGetter(SettlementType::kind),
            Identifier.CODEC.listOf().fieldOf("structures").forGetter(SettlementType::structures),
            Codec.STRING.listOf().optionalFieldOf("stages", List.of()).forGetter(SettlementType::stages),
            Codec.STRING.optionalFieldOf("steward").forGetter(SettlementType::steward),
            Codec.STRING.listOf().optionalFieldOf("names", List.of()).forGetter(SettlementType::names),
            NameParts.CODEC.optionalFieldOf("name_parts", NameParts.NONE).forGetter(SettlementType::nameParts),
            Codec.unboundedMap(Codec.STRING, Codec.INT).optionalFieldOf("default_residents", Map.of()).forGetter(SettlementType::defaultResidents),
            Codec.INT.listOf().optionalFieldOf("stage_beds", List.of()).forGetter(SettlementType::stageBeds),
            Codec.unboundedMap(Identifier.CODEC, Codec.INT).optionalFieldOf("structure_stages", Map.of()).forGetter(SettlementType::structureStages),
            Codec.unboundedMap(Codec.STRING, Staff.CODEC).listOf().optionalFieldOf("staffing", List.of()).forGetter(SettlementType::staffing),
            Codec.unboundedMap(Codec.STRING, NpcTier.CODEC).optionalFieldOf("tier_caps", Map.of()).forGetter(SettlementType::tierCaps),
            Codec.unboundedMap(Identifier.CODEC, Codec.INT).listOf().optionalFieldOf("needs", List.of()).forGetter(SettlementType::needs),
            Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("outputs", Map.of()).forGetter(SettlementType::outputs),
            Codec.unboundedMap(Identifier.CODEC, Codec.doubleRange(0, Double.MAX_VALUE)).optionalFieldOf("needs_per_head", Map.of())
                    .forGetter(SettlementType::needsPerHead)
    ).apply(instance, SettlementType::new));

    /** The stage a freshly surveyed settlement of this structure starts at. */
    public int startingStage(Identifier structure, int beds) {
        int stage = 0;
        for (int i = 0; i < stageBeds.size(); i++)
            if (beds >= stageBeds.get(i))
                stage = i;
        return Math.clamp(Math.max(stage, structureStages.getOrDefault(structure, 0)), 0, STAGES - 1);
    }

    /** The jobs the stage needs, or the default residents if the type has no staffing table. */
    public Map<String, Integer> staffingAt(int stage) {
        Map<String, Integer> counts = new LinkedHashMap<>();
        staffAt(stage).forEach((job, staff) -> counts.put(job, staff.count()));
        return counts;
    }

    /** The stage's staff with their tier odds; default residents count as Novices. */
    public Map<String, Staff> staffAt(int stage) {
        if (!staffing.isEmpty())
            return staffing.get(Math.clamp(stage, 0, staffing.size() - 1));
        Map<String, Staff> staff = new LinkedHashMap<>();
        defaultResidents.forEach((job, count) -> staff.put(job, Staff.of(count)));
        return staff;
    }

    public NpcTier capFor(String job) {
        return tierCaps.getOrDefault(job, NpcTier.MASTER);
    }

    /** The least of each good the stage uses a day, by item tag. */
    public Map<Identifier, Integer> needsAt(int stage) {
        return needs.isEmpty() ? Map.of() : needs.get(Math.clamp(stage, 0, needs.size() - 1));
    }

    /** What a settlement of this many residents uses a day: each resident's share, never below the stage's least. */
    public Map<Identifier, Integer> needsAt(int stage, int residents) {
        Map<Identifier, Integer> found = new LinkedHashMap<>(needsAt(stage));
        needsPerHead.forEach((tag, perHead) -> found.merge(tag, (int) Math.ceil(perHead * Math.max(0, residents) - WHOLE_SHARE), Math::max));
        return found;
    }

    /** Every good the stage can need, whatever its residents. */
    public Set<Identifier> needTags(int stage) {
        Set<Identifier> tags = new LinkedHashSet<>(needsAt(stage).keySet());
        tags.addAll(needsPerHead.keySet());
        return tags;
    }

    /** The job_output entry for a job at this stage: the type's own entry if it names one, else a herdsman's herd, as herdsman_goats. */
    public String outputKey(int stage, String job) {
        String own = outputs.get(job);
        if (own != null)
            return own;
        Staff staff = staffAt(stage).get(job);
        return staff == null || staff.herd().isEmpty() ? job : job + "_" + staff.herd().get();
    }

    /** One stage's places for a job: how many, their Novice to Master odds, and for herdsmen the herd. */
    public record Staff(int count, List<Integer> tiers, Optional<String> herd) {
        public static final List<Integer> ALL_NOVICE = List.of(100, 0, 0, 0);
        private static final Codec<Staff> FULL = RecordCodecBuilder.create(instance -> instance.group(
                Codec.INT.fieldOf("count").forGetter(Staff::count),
                Codec.INT.listOf().optionalFieldOf("tiers", ALL_NOVICE).forGetter(Staff::tiers),
                Codec.STRING.optionalFieldOf("herd").forGetter(Staff::herd)
        ).apply(instance, Staff::new));
        // A bare count is the older form
        public static final Codec<Staff> CODEC = Codec.either(Codec.INT, FULL)
                .xmap(either -> either.map(Staff::of, staff -> staff), Either::right);

        public static Staff of(int count) {
            return new Staff(count, ALL_NOVICE, Optional.empty());
        }

        public NpcTier roll(Random random, NpcTier cap) {
            return NpcTier.roll(tiers, random).atMost(cap);
        }

        /** The odds as shares that sum to 1, with any odds above the cap given to the cap. Empty odds are all Novice. */
        public double[] shares(NpcTier cap) {
            double[] shares = new double[NpcTier.values().length];
            double total = 0;
            for (int i = 0; i < Math.min(tiers.size(), shares.length); i++) {
                double odds = Math.max(0, tiers.get(i));
                shares[Math.min(i, cap.ordinal())] += odds;
                total += odds;
            }
            if (total <= 0) {
                shares[0] = 1;
                return shares;
            }
            for (int i = 0; i < shares.length; i++)
                shares[i] /= total;
            return shares;
        }
    }

    public String stageName(int stage) {
        return stage >= 0 && stage < stages.size() ? stages.get(stage) : String.valueOf(stage + 1);
    }

    public record NameParts(List<String> starts, List<String> ends) {
        public static final NameParts NONE = new NameParts(List.of(), List.of());
        public static final Codec<NameParts> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.listOf().fieldOf("starts").forGetter(NameParts::starts),
                Codec.STRING.listOf().fieldOf("ends").forGetter(NameParts::ends)
        ).apply(instance, NameParts::new));
    }

    public enum Kind implements StringIdentifiable {
        SETTLEMENT, OUTPOST;

        public static final Codec<Kind> CODEC = StringIdentifiable.createCodec(Kind::values);

        @Override
        public String asString() {
            return name().toLowerCase(Locale.ROOT);
        }
    }
}
