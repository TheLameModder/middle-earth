package net.sevenstars.middleearth.features.world.settlement;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.DoubleSupplier;

/**
 * What hunters know of the wild herds on their grounds, one record per ground and kind of animal: the adults there,
 * the most counted (its peak) and the kills it can spare. A herd grows by its breeding pairs up to that peak, the spare
 * kills grow by a share of the adults above one pair, and a live count always replaces the estimate. Each ground also
 * has a carrying capacity from its biome's own spawns, shared by every kind on it: the peaks are cut to their shares
 * of it, and young are only born while the ground, and the site's grounds together, hold fewer animals than that.
 * Settlements keep theirs with their work, so unloaded days still move it; camps keep theirs in memory.
 */
public final class HerdBook {
    public static final double YOUNG_PER_PAIR = 0.25;
    public static final double TAKE_SHARE = 0.10;
    /** One breeding pair is never hunted. */
    public static final int FLOOR = 2;
    public static final double MAX_ALLOWANCE = 3;
    public static final int MAX_GROUNDS = 16;
    public static final int MAX_KINDS = 16;
    /** By a year every herd has reached its peak and every allowance its cap, so longer gaps cost no more. */
    private static final int MAX_CATCH_UP = 365;
    /** The hunter job_output line is about a sheep and a rabbit a day. */
    public static final int OFFSCREEN_KILLS_PER_WORKER = 2;
    public static final String HUNTER_JOB = "hunter";
    /** How far a ground's census reaches. */
    public static final int CENSUS_REACH = 34;
    private static final double CENSUS_CHUNKS = Math.PI * CENSUS_REACH * CENSUS_REACH / (16 * 16);
    /** A ground holds half as many again as the land starts with. */
    public static final double CAPACITY_FACTOR = 1.5;
    public static final int MAX_CAPACITY = 24;

    public record Herd(double adults, int peak, long day, double allowance, long bornDay) {
        public static final Codec<Herd> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.doubleRange(0, Integer.MAX_VALUE).fieldOf("adults").forGetter(Herd::adults),
                Codec.intRange(0, Integer.MAX_VALUE).fieldOf("peak").forGetter(Herd::peak),
                Codec.LONG.fieldOf("day").forGetter(Herd::day),
                Codec.doubleRange(0, MAX_ALLOWANCE).optionalFieldOf("allowance", 0.0).forGetter(Herd::allowance),
                Codec.LONG.optionalFieldOf("born_day", 0L).forGetter(Herd::bornDay)
        ).apply(i, Herd::new));

        /** A herd seen for the first time: nothing spare yet, so a new ground is never hunted on its first day. */
        public static Herd firstCount(int adults, long today) {
            return new Herd(adults, adults, today, 0, today);
        }

        public static int pairs(double adults) {
            return (int) Math.floor(adults) / 2;
        }

        /** Moves the herd to today: each day the pairs add young up to the peak, and a share of the adults above the floor comes spare. */
        public Herd advance(long today) {
            long days = Math.min(MAX_CATCH_UP, today - day);
            if(days <= 0)
                return this;
            double grown = adults;
            double spare = allowance;
            for(long d = 0; d < days; d++) {
                spare = Math.min(MAX_ALLOWANCE, spare + TAKE_SHARE * Math.max(0, grown - FLOOR));
                grown = Math.min(peak, grown + YOUNG_PER_PAIR * pairs(grown));
            }
            return new Herd(grown, peak, today, spare, bornDay);
        }

        /** A live count replaces the estimate and may raise the peak; the allowance carries on. */
        public Herd counted(int live, long today) {
            Herd now = advance(today);
            return new Herd(live, Math.max(now.peak, live), today, now.allowance, now.bornDay);
        }

        public boolean canTake() {
            return allowance >= 1 && Math.floor(adults) > FLOOR;
        }

        public Herd took() {
            return new Herd(Math.max(0, adults - 1), peak, day, Math.max(0, allowance - 1), bornDay);
        }

        /** One chance of young a day, kept with the herd so a site counted twice in a day doesn't roll twice. */
        public boolean canBirth(long today) {
            return bornDay < today;
        }

        public Herd rolledBirths(long today) {
            return new Herd(adults, peak, day, allowance, today);
        }

        public Herd withPeak(int most) {
            return new Herd(adults, most, day, allowance, bornDay);
        }

        /** The chance of at least one young in a day when each pair has its own chance; at most one is born a day. */
        public static double birthChance(int pairs) {
            return pairs <= 0 ? 0 : 1 - Math.pow(1 - YOUNG_PER_PAIR, pairs);
        }

        /** Kills this herd can give now without dropping below the floor. */
        public int spareKills() {
            return (int) Math.max(0, Math.min(Math.floor(allowance), Math.floor(adults) - FLOOR));
        }
    }

    /** One kind's live count on a ground: its grown animals and its young. */
    public record Tally(int adults, int young) {}

    /** A herd that has young today. */
    public record Birth(BlockPos ground, Identifier kind) {}

    private static final Tally NONE = new Tally(0, 0);

    // Room left while the census runs: what a ground, or the whole site, may hold and holds so far
    private static final class Space {
        private final int capacity;
        private int held;

        Space(int capacity, int held) {
            this.capacity = capacity;
            this.held = held;
        }

        boolean hasRoom() {
            return held < capacity;
        }
    }

    private record Capacity(BlockPos ground, int capacity) {
        static final Codec<Capacity> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("ground").forGetter(Capacity::ground),
                Codec.intRange(0, MAX_CAPACITY).fieldOf("capacity").forGetter(Capacity::capacity)
        ).apply(i, Capacity::new));
    }

    private record Entry(BlockPos ground, Identifier kind, Herd herd) {
        static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("ground").forGetter(Entry::ground),
                Identifier.CODEC.fieldOf("kind").forGetter(Entry::kind),
                Herd.CODEC.fieldOf("herd").forGetter(Entry::herd)
        ).apply(i, Entry::new));
    }

    public static final Codec<HerdBook> CODEC = RecordCodecBuilder.create(i -> i.group(
            Entry.CODEC.listOf().optionalFieldOf("herds", List.of()).forGetter(HerdBook::entries),
            Capacity.CODEC.listOf().optionalFieldOf("capacities", List.of()).forGetter(HerdBook::capacityList)
    ).apply(i, HerdBook::of));

    private final Map<BlockPos, Map<Identifier, Herd>> grounds = new HashMap<>();
    private final Map<BlockPos, Integer> capacities = new HashMap<>();

    private static HerdBook of(List<Entry> entries, List<Capacity> capacities) {
        HerdBook book = new HerdBook();
        for(Capacity capacity : capacities)
            book.setCapacity(capacity.ground(), capacity.capacity());
        for(Entry entry : entries)
            book.put(entry.ground(), entry.kind(), entry.herd());
        return book;
    }

    private List<Capacity> capacityList() {
        List<Capacity> list = new ArrayList<>();
        capacities.forEach((ground, capacity) -> list.add(new Capacity(ground, capacity)));
        list.sort(Comparator.comparingLong(capacity -> capacity.ground().asLong()));
        return list;
    }

    /** The share of a biome's creature spawns that are hunted kinds, as animals per chunk the land starts with. */
    public static double naturalPerChunk(double spawnProbability, double huntedWeightTimesGroup, double totalWeight) {
        if(totalWeight <= 0 || spawnProbability <= 0 || spawnProbability >= 1)
            return 0;
        return spawnProbability / (1 - spawnProbability) * huntedWeightTimesGroup / totalWeight;
    }

    /** What a ground's census area can carry at that density. */
    public static int capacity(double naturalPerChunk) {
        return (int) Math.min(MAX_CAPACITY, Math.ceil(CAPACITY_FACTOR * naturalPerChunk * CENSUS_CHUNKS));
    }

    public boolean hasCapacity(BlockPos ground) {
        return capacities.containsKey(ground);
    }

    /** Set once, when a ground is first counted; past the ground cap it is left unset, and an unset ground has no young. */
    public void setCapacity(BlockPos ground, int capacity) {
        if(capacities.size() < MAX_GROUNDS || capacities.containsKey(ground))
            capacities.put(ground.toImmutable(), Math.clamp(capacity, 0, MAX_CAPACITY));
    }

    private List<Entry> entries() {
        List<Entry> entries = new ArrayList<>();
        grounds.forEach((ground, herds) -> herds.forEach((kind, herd) -> entries.add(new Entry(ground, kind, herd))));
        entries.sort(Comparator.comparingLong((Entry entry) -> entry.ground().asLong()).thenComparing(entry -> entry.kind().toString()));
        return entries;
    }

    public boolean isEmpty() {
        return grounds.isEmpty() && capacities.isEmpty();
    }

    public @Nullable Herd get(BlockPos ground, Identifier kind) {
        Map<Identifier, Herd> herds = grounds.get(ground);
        return herds == null ? null : herds.get(kind);
    }

    public Map<Identifier, Herd> herdsOn(BlockPos ground) {
        return grounds.getOrDefault(ground, Map.of());
    }

    /** Keeps the herd; past the caps a new ground or kind is left unrecorded, which only means it isn't hunted. */
    public void put(BlockPos ground, Identifier kind, Herd herd) {
        Map<Identifier, Herd> herds = grounds.get(ground);
        if(herds == null) {
            if(grounds.size() >= MAX_GROUNDS)
                return;
            herds = new HashMap<>();
            grounds.put(ground.toImmutable(), herds);
        }
        if(herds.size() < MAX_KINDS || herds.containsKey(kind))
            herds.put(kind, herd);
    }

    /**
     * Takes today's live counts for the grounds that could be counted in full; every other ground keeps its estimate.
     * Each herd gets one roll a day for young, and has them only while its adults and young are below its peak, its
     * ground holds fewer than its capacity and the site's grounds together hold fewer than theirs.
     */
    public List<Birth> census(Map<BlockPos, Map<Identifier, Tally>> live, long today, DoubleSupplier roll) {
        List<Birth> births = new ArrayList<>();
        Space site = new Space(siteCapacity(), siteHolds(live));
        live.forEach((ground, tallies) -> countGround(ground, tallies, today, roll, site, births));
        return births;
    }

    private void countGround(BlockPos ground, Map<Identifier, Tally> tallies, long today, DoubleSupplier roll, Space site, List<Birth> births) {
        Integer capacity = capacities.get(ground);
        Space room = new Space(capacity == null ? 0 : capacity, holds(tallies));
        Map<Identifier, Herd> herds = counted(ground, tallies, today);
        if(capacity != null)
            fit(herds, capacity);
        herds.forEach((kind, herd) -> {
            if(herd.canBirth(today)) {
                if(site.hasRoom() && room.hasRoom() && bears(herd, tallies.getOrDefault(kind, NONE), roll)) {
                    births.add(new Birth(ground, kind));
                    site.held++;
                    room.held++;
                }
                herd = herd.rolledBirths(today);
            }
            put(ground, kind, herd);
        });
    }

    // Every herd known on the ground or seen there today, with today's live count
    private Map<Identifier, Herd> counted(BlockPos ground, Map<Identifier, Tally> tallies, long today) {
        Map<Identifier, Herd> herds = new HashMap<>(herdsOn(ground));
        for(Identifier kind : tallies.keySet())
            herds.putIfAbsent(kind, null);
        herds.replaceAll((kind, was) -> {
            int adults = tallies.getOrDefault(kind, NONE).adults();
            return was == null ? Herd.firstCount(adults, today) : was.counted(adults, today);
        });
        return herds;
    }

    // Peaks that together pass the capacity are cut to their share of it, so animals wandering in never raise it; never
    // below a pair and one, or a herd hunted to its floor could never breed again. Ground and site room still bound births
    private static void fit(Map<Identifier, Herd> herds, int capacity) {
        int peaks = 0;
        for(Herd herd : herds.values())
            peaks += herd.peak();
        if(peaks <= capacity)
            return;
        int total = peaks;
        herds.replaceAll((kind, herd) -> herd.withPeak(Math.min(herd.peak(), Math.max(FLOOR + 1, herd.peak() * capacity / total))));
    }

    private static int holds(Map<Identifier, Tally> tallies) {
        int held = 0;
        for(Tally tally : tallies.values())
            held += tally.adults() + tally.young();
        return held;
    }

    private int siteCapacity() {
        int capacity = 0;
        for(int each : capacities.values())
            capacity += each;
        return capacity;
    }

    // Live counts where there are any, and the estimates of the grounds that couldn't be counted today
    private int siteHolds(Map<BlockPos, Map<Identifier, Tally>> live) {
        int held = 0;
        for(Map<Identifier, Tally> tallies : live.values())
            held += holds(tallies);
        for(Map.Entry<BlockPos, Map<Identifier, Herd>> ground : grounds.entrySet()) {
            if(live.containsKey(ground.getKey()))
                continue;
            for(Herd herd : ground.getValue().values())
                held += (int) Math.floor(herd.adults());
        }
        return held;
    }

    private static boolean bears(Herd herd, Tally tally, DoubleSupplier roll) {
        int pairs = Herd.pairs(tally.adults());
        return pairs > 0 && tally.adults() + tally.young() < herd.peak() && roll.getAsDouble() < Herd.birthChance(pairs);
    }

    /** Whether any recorded herd on the ground can spare a kill today; a ground never counted may be tried once. */
    public boolean hasSpare(BlockPos ground, long today) {
        Map<Identifier, Herd> herds = grounds.get(ground);
        if(herds == null)
            return true;
        for(Herd herd : herds.values())
            if(herd.advance(today).canTake())
                return true;
        return false;
    }

    /**
     * How many of the hunters' worker-days an unloaded day allows: none without demand they fill, as many as before
     * where no ground was ever counted, otherwise as many as the herds' spare kills cover, which are spent.
     */
    public double offscreenWorkers(double workers, boolean wanted, long today) {
        if(!wanted || workers <= 0)
            return 0;
        if(grounds.isEmpty())
            return workers;
        int wantedKills = (int) Math.ceil(workers * OFFSCREEN_KILLS_PER_WORKER);
        int kills = 0;
        for(Map<Identifier, Herd> herds : grounds.values()) {
            for(Map.Entry<Identifier, Herd> entry : herds.entrySet()) {
                Herd herd = entry.getValue().advance(today);
                int take = Math.min(herd.spareKills(), wantedKills - kills);
                for(int k = 0; k < take; k++)
                    herd = herd.took();
                entry.setValue(herd);
                kills += take;
            }
        }
        return Math.min(workers, kills / (double) OFFSCREEN_KILLS_PER_WORKER);
    }

    /** How many open food and input demands one of these goods would go towards. */
    public static int demandScore(List<Identifier> goods, List<Demand> open, SettlementNeeds.Goods tags) {
        int score = 0;
        for(Demand demand : open) {
            if(demand.goods().isEmpty() || demand.kind() != Demand.Kind.FOOD && demand.kind() != Demand.Kind.INPUT)
                continue;
            for(Identifier item : goods) {
                if(tags.isIn(item, demand.goods().get())) {
                    score++;
                    break;
                }
            }
        }
        return score;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof HerdBook book && grounds.equals(book.grounds) && capacities.equals(book.capacities);
    }

    @Override
    public int hashCode() {
        return 31 * grounds.hashCode() + capacities.hashCode();
    }
}
