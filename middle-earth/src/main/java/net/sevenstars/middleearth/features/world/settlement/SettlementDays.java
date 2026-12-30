package net.sevenstars.middleearth.features.world.settlement;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Vec3d;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.special.structureManager.marker.MarkerKind;
import net.sevenstars.middleearth.features.npcs.ai.NpcDetail;
import net.sevenstars.middleearth.features.npcs.classes.data.StationKind;
import net.sevenstars.middleearth.features.npcs.jobs.JobKind;
import net.sevenstars.middleearth.features.npcs.jobs.NpcJob;
import net.sevenstars.middleearth.features.npcs.jobs.NpcJobs;
import net.sevenstars.middleearth.features.npcs.jobs.NpcTier;
import net.sevenstars.middleearth.features.world.economy.Prices;
import net.sevenstars.middleearth.features.world.performance.Performance;
import net.sevenstars.middleearth.features.world.registry.WorldRegistries;
import net.sevenstars.middleearth.features.world.save.WorldState;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * What a settlement's day does: living residents no player is near enough to watch make their goods into the stores
 * copy (written into loaded chests by StoreSync), as long as the survey found where their job works; everyone eats one food,
 * tax comes in (less the faction's tithe), upkeep goes out (paid by the faction unless a player is steward),
 * timed effects count down, trade nudges fade and prosperity moves toward its target. Then the needs check posts
 * demands for what runs low, and the faction's other settlements may sell it (SettlementTrade). Outposts only keep
 * their strength.
 */
public final class SettlementDays {
    public enum Title { DEFENCELESS, WEAK, GUARDED, STRONG, FORTIFIED }

    public record Outcome(long production, long income, long tithe, long upkeep, boolean factionPaid, int eaten, int deserted) {
        static final Outcome NONE = new Outcome(0, 0, 0, 0, true, 0, 0);
    }

    public record Parts(int food, int jobs, int safety, int housing, int tax, int unpaid, int effects) {
        public int total() {
            return Math.clamp(food + jobs + safety + housing + tax + unpaid + effects, 0, 100);
        }
    }

    private SettlementDays() {}

    public static void register() {
        SettlementTicks.onDay(SettlementDays::onDay);
    }

    /** The record's numbers, starting them if it has none: prosperity from the rules, treasury worth some days of upkeep. */
    public static SettlementEconomy economyOf(SettlementRecord record, SettlementRules rules) {
        if (record.economy() == null)
            record.setEconomy(SettlementEconomy.start(rules, (long) rules.money().startDays() * upkeep(record, rules)));
        return record.economy();
    }

    private static void onDay(ServerWorld world, SettlementRecord record, long day) {
        MinecraftServer server = world.getServer();
        boolean loaded = world.isChunkLoaded(record.center().getX() >> 4, record.center().getZ() >> 4);
        Registry<JobOutput> outputs = server.getRegistryManager().getOrThrow(WorldRegistries.JOB_OUTPUT);
        Outcome outcome = runDay(record, Settlements.typeOf(server, record), SettlementRules.get(server),
                job -> outputs.get(MiddleEarth.id(job)), job -> canWork(server, record, job), isAttended(world, record),
                day * TickScheduler.DAY_TICKS);
        SettlementTrade.trade(world, record, day * TickScheduler.DAY_TICKS);
        WorldState.get(server).addTithe(record.faction(), outcome.tithe());
        if (loaded)
            StoreSync.sync(world, record);
        Settlements.markChanged(world, record);
    }

    public static Outcome runDay(SettlementRecord record, @Nullable SettlementType type, SettlementRules rules,
                                 Function<String, @Nullable JobOutput> outputs, boolean attended) {
        return runDay(record, type, rules, outputs, job -> true, attended);
    }

    public static Outcome runDay(SettlementRecord record, @Nullable SettlementType type, SettlementRules rules,
                                 Function<String, @Nullable JobOutput> outputs, Predicate<String> working, boolean attended) {
        return runDay(record, type, rules, outputs, working, attended, 0);
    }

    /**
     * attended: a player is near enough that the residents run their routines (full or reduced detail), so their own
     * work fills the stores and the tick adds none. working: whether a job has its workplace here. now: the demand
     * board's clock, in ticks of the day count.
     */
    public static Outcome runDay(SettlementRecord record, @Nullable SettlementType type, SettlementRules rules,
                                 Function<String, @Nullable JobOutput> outputs, Predicate<String> working, boolean attended, long now) {
        SettlementEconomy economy = economyOf(record, rules);
        Prices.fade(economy, rules);
        if (record.kind() == SettlementType.Kind.OUTPOST)
            return Outcome.NONE;
        SettlementRules.Upkeep up = rules.upkeep();
        boolean stewarded = record.hasPlayerSteward();
        boolean idle = stewarded && economy.unpaidDays >= up.idleDay();

        long production = idle ? 0 : produce(record, type, outputs, working, attended, economy, now / TickScheduler.DAY_TICKS);

        int eaten = eat(economy, record.residentCount());

        long income = Math.round(production * economy.taxRate / 100.0 * scale(economy.prosperity, rules));
        long tithe = income * rules.money().tithe() / 100;
        economy.treasury += income - tithe;

        long upkeep = upkeep(record, rules);
        int deserted = 0;
        if (!stewarded) {
            economy.unpaidDays = 0;
        } else if (economy.treasury >= upkeep) {
            economy.treasury -= upkeep;
            economy.unpaidDays = 0;
        } else {
            economy.unpaidDays++;
            if (economy.unpaidDays >= up.desertDay() && (economy.unpaidDays - up.desertDay()) % up.desertEvery() == 0)
                deserted = desert(record, rules);
        }
        economy.lastIncome = income - tithe;
        economy.lastUpkeep = upkeep;

        int target = targetFor(record, type, rules, outputs);
        if (Math.abs(target - economy.target) >= rules.prosperity().rapidJump())
            economy.rapidDays = rules.prosperity().rapidDays();
        else if (economy.rapidDays > 0)
            economy.rapidDays--;
        economy.target = target;
        int step = rules.prosperity().step();
        economy.prosperity = Math.clamp(economy.prosperity + Math.clamp(target - economy.prosperity, -step, step), 0, 100);
        keepUp(record, type, rules.growth(), economy, now);

        List<SettlementEconomy.Effect> left = new ArrayList<>();
        for (SettlementEconomy.Effect effect : economy.effects)
            if (effect.days() > 1)
                left.add(new SettlementEconomy.Effect(effect.id(), effect.value(), effect.days() - 1));
        economy.effects.clear();
        economy.effects.addAll(left);
        return new Outcome(production, income, tithe, upkeep, !stewarded, eaten, deserted);
    }

    /**
     * The day's worth of every working resident, scaled by the stage's tier mix for the job (its odds held to the cap).
     * Unattended, their goods go into the stores copy too, with each Master's master_items and master_stacks on top,
     * and the day's making counts toward the sustained check. Producers work first, so a cook can use what today's
     * hunters brought in; a converter takes its inputs from the copy and makes in proportion to what it found.
     */
    private static long produce(SettlementRecord record, @Nullable SettlementType type, Function<String, @Nullable JobOutput> outputs,
                                Predicate<String> working, boolean attended, SettlementEconomy economy, long day) {
        if (!attended)
            economy.work.newDay(type == null ? Set.of() : type.needTags(record.stage()));
        List<Map.Entry<String, JobOutput>> jobs = new ArrayList<>();
        for (String job : record.residents().keySet()) {
            JobOutput output = outputFor(record, type, outputs, job);
            if (output != null && working.test(job))
                jobs.add(Map.entry(job, output));
        }
        jobs.sort(Comparator.comparing((Map.Entry<String, JobOutput> entry) -> entry.getValue().converts()).thenComparing(Map.Entry::getKey));
        long production = 0;
        Set<String> making = new HashSet<>();
        for (var entry : jobs) {
            String job = entry.getKey();
            JobOutput output = entry.getValue();
            int people = record.residents().getOrDefault(job, 0);
            double[] shares = tierShares(record, type, job);
            double scale = output.scale(shares);
            if (attended) {
                production += Math.round(output.value() * people * scale);
                continue;
            }
            double workers = people * scale;
            double masters = people * shares[NpcTier.MASTER.ordinal()];
            if (HerdBook.HUNTER_JOB.equals(job) || output.culls()) {
                // Off screen they take only what open demand wants and the herds can spare
                double allowed = economy.work.herds().offscreenWorkers(workers, huntWanted(type, economy, output), day);
                masters = workers <= 0 ? 0 : masters * allowed / workers;
                workers = allowed;
            }
            Making makingFor = new Making(record, type, economy, job, making);
            double share = ConverterInputs.share(output.uses(), workers, economy.stores, SettlementNeeds.REGISTRY);
            if (!output.uses().isEmpty())
                takeInputs(makingFor, output.uses(), workers * share);
            production += Math.round(output.value() * people * scale * (output.uses().isEmpty() ? 1 : share));
            make(makingFor, output, workers * share, masters * share);
        }
        if (!attended)
            economy.work.keepRemainders(making);
        return production;
    }

    private static void takeInputs(Making making, List<JobOutput.Use> uses, double workers) {
        for (int i = 0; i < uses.size(); i++) {
            JobOutput.Use use = uses.get(i);
            int count = making.finish("use/" + i, use.count() * workers);
            ConverterInputs.picks(count, use.tags(), making.economy().stores, SettlementNeeds.REGISTRY)
                    .forEach((item, taken) -> making.economy().change(item, -taken));
        }
    }

    // A settlement with no type has no needs, so nothing to hold its hunters to
    private static boolean huntWanted(@Nullable SettlementType type, SettlementEconomy economy, JobOutput output) {
        if (type == null)
            return true;
        List<Identifier> goods = new ArrayList<>(output.items().keySet());
        return HerdBook.demandScore(goods, economy.work.demands().byPriority(kind -> 0), SettlementNeeds.REGISTRY) > 0;
    }

    private record Making(SettlementRecord record, @Nullable SettlementType type, SettlementEconomy economy, String job, Set<String> keys) {
        // Adds the share to what is half-made under the key, so a fraction of an item a day still adds up
        int finish(String part, double amount) {
            String key = job + "/" + part;
            keys.add(key);
            return economy.work.finish(key, amount);
        }

        void made(Identifier item, int count) {
            if (count > 0)
                for (Identifier need : SettlementNeeds.needsOf(item, type, record.stage(), SettlementNeeds.REGISTRY))
                    economy.work.made(need, count);
        }
    }

    private static void make(Making making, JobOutput output, double workers, double masters) {
        SettlementEconomy economy = making.economy();
        output.items().forEach((item, count) -> {
            int made = making.finish(item.toString(), count * workers);
            economy.change(item, made);
            making.made(item, made);
        });
        output.masterItems().forEach((item, count) -> {
            int made = making.finish("master/" + item, count * masters);
            economy.change(item, made);
            making.made(item, made);
        });
        makeStacks(making, output.stacks(), "stack/", workers);
        makeStacks(making, output.masterStacks(), "master_stack/", masters);
    }

    private static void makeStacks(Making making, List<ItemStack> stacks, String part, double workers) {
        for (int i = 0; i < stacks.size(); i++) {
            ItemStack stack = stacks.get(i);
            int made = making.finish(part + i, stack.getCount() * workers);
            making.economy().addStack(stack, made);
            making.made(Registries.ITEM.getId(stack.getItem()), made);
        }
    }

    // The stage-up streak, the needs check and its demands, and the board's expiry
    private static void keepUp(SettlementRecord record, @Nullable SettlementType type, SettlementRules.Growth growth,
                               SettlementEconomy economy, long now) {
        SettlementWork work = economy.work;
        boolean prosperous = economy.prosperity >= growth.stageProsperity();
        work.setProsperousDays(prosperous ? Math.min(work.prosperousDays() + 1, growth.stageDays()) : 0);
        SettlementNeeds.postDemands(record, SettlementNeeds.check(record, type, economy, SettlementNeeds.REGISTRY), growth, now);
        work.demands().expire(now, kind -> growth.kind(kind).expiryDays() * (long) TickScheduler.DAY_TICKS);
    }

    private static @Nullable JobOutput outputFor(SettlementRecord record, @Nullable SettlementType type, Function<String, @Nullable JobOutput> outputs, String job) {
        if (type != null) {
            String key = type.outputKey(record.stage(), job);
            JobOutput own = key.equals(job) ? null : outputs.apply(key);
            if (own != null)
                return own;
        }
        return outputs.apply(job);
    }

    /** Novice to Master shares for a job at the record's stage; a job the type doesn't staff counts as all Novice. */
    public static double[] tierShares(SettlementRecord record, @Nullable SettlementType type, String job) {
        SettlementType.Staff staff = type == null ? null : type.staffAt(record.stage()).get(job);
        if (staff == null)
            return SettlementType.Staff.of(0).shares(NpcTier.NOVICE);
        return staff.shares(type.capFor(job));
    }

    // Residents only run their routines where entities tick, which can end short of the NPC view distance
    public static boolean isAttended(ServerWorld world, SettlementRecord record) {
        if (!world.shouldTickEntityAt(record.center()))
            return false;
        double range = NpcDetail.heldEdge(Performance.current(), world.getServer());
        return attendedBy(world.getPlayers(), record.center().toCenterPos(), range);
    }

    /** Any player within range of the centre, spectators too: they keep residents at work just as NpcDetail counts them. */
    public static boolean attendedBy(Iterable<? extends PlayerEntity> players, Vec3d centre, double range) {
        for (PlayerEntity player : players)
            if (player.squaredDistanceTo(centre) <= range * range)
                return true;
        return false;
    }

    /** Crafters and traders work only where the survey found one of their stations or markers; gatherers, admins and duties always do. */
    public static boolean canWork(MinecraftServer server, SettlementRecord record, String job) {
        return !record.residentsCounted() || hasWorkplace(server, job, record.staff().workplaces());
    }

    public static boolean hasWorkplace(MinecraftServer server, String job, Collection<String> workplaces) {
        NpcJob found = jobOf(server, job);
        return found == null || !found.kind().needsWorkSite() || worksWith(found.stations().stream().map(StationKind::asString).toList(),
                found.stationMarkers().stream().map(MarkerKind::asString).toList(), workplaces);
    }

    /**
     * A food gatherer that names a station, such as the farmer's field, gets a bed only where the survey found one, so
     * nobody makes food unattended that the same place couldn't give them loaded.
     */
    public static boolean hasFoodGround(MinecraftServer server, String job, Collection<String> workplaces) {
        NpcJob found = jobOf(server, job);
        if (found == null || found.kind() != JobKind.GATHERER || found.stations().isEmpty())
            return true;
        return worksWith(found.stations().stream().map(StationKind::asString).toList(), List.of(), workplaces);
    }

    private static @Nullable NpcJob jobOf(MinecraftServer server, String job) {
        NpcJob found = NpcJobs.get(server.getRegistryManager(), MiddleEarth.id(job));
        return found != null ? found : NpcJobs.get(MiddleEarth.id(job));
    }

    public static boolean worksWith(List<String> stations, List<String> markers, Collection<String> workplaces) {
        if (stations.isEmpty() && markers.isEmpty())
            return true;
        return stations.stream().anyMatch(workplaces::contains) || markers.stream().anyMatch(workplaces::contains);
    }

    /**
     * The prosperity target. A garrison, a settlement with no food job, is fed only by its faction's trade, so when
     * none can supply it, hunger alone never pulls its target below where every settlement starts.
     */
    public static int targetFor(SettlementRecord record, @Nullable SettlementType type, SettlementRules rules,
                                Function<String, @Nullable JobOutput> outputs) {
        Parts parts = target(record, type, rules);
        if (!isGarrison(record, type, outputs))
            return parts.total();
        Parts fed = new Parts(rules.target().foodMax(), parts.jobs(), parts.safety(), parts.housing(), parts.tax(), parts.unpaid(), parts.effects());
        return Math.max(parts.total(), Math.min(rules.prosperity().start(), fed.total()));
    }

    public static boolean isGarrison(SettlementRecord record, @Nullable SettlementType type, Function<String, @Nullable JobOutput> outputs) {
        if (record.kind() != SettlementType.Kind.SETTLEMENT || record.residentCount() == 0)
            return false;
        for (String job : record.residents().keySet())
            if (Settlements.isFoodJob(outputFor(record, type, outputs, job)))
                return false;
        return true;
    }

    public static Parts target(SettlementRecord record, @Nullable SettlementType type, SettlementRules rules) {
        SettlementEconomy economy = economyOf(record, rules);
        SettlementRules.Target t = rules.target();
        int residents = record.residentCount();
        int food = residents == 0 ? t.foodMax() : (int) (t.foodMax() * Math.min(1.0, foodCount(economy) / (double) residents / t.foodDays()));
        int expected = type == null ? 0 : type.staffingAt(record.stage()).values().stream().mapToInt(Integer::intValue).sum();
        if (record.beds() > 0)
            expected = Math.min(expected, record.beds());
        int jobs = expected == 0 ? t.jobsMax() : (int) (t.jobsMax() * Math.min(1.0, residents / (double) expected));
        int safety = t.safetyByTitle().getOrDefault(title(record, rules).name().toLowerCase(java.util.Locale.ROOT), 0);
        double neededSpare = residents * t.housingSpareShare();
        int housing = record.beds() == 0 || neededSpare <= 0 ? 0
                : (int) (t.housingMax() * Math.clamp((record.beds() - residents) / neededSpare, 0.0, 1.0));
        int rate = economy.taxRate;
        int tax = rate < t.taxNeutral() ? Math.min(t.lowTaxCap(), (t.taxNeutral() - rate) * t.taxStep()) : -(rate - t.taxNeutral()) * t.taxStep();
        int unpaid = economy.unpaidDays > 0 ? t.unpaidUpkeep() : 0;
        int effects = economy.effects.stream().mapToInt(SettlementEconomy.Effect::value).sum();
        return new Parts(food, jobs, safety, housing, tax, unpaid, effects);
    }

    public static int strength(SettlementRecord record, SettlementRules rules) {
        SettlementRules.Strength s = rules.strength();
        int points = 0;
        boolean captain = false;
        for (var resident : record.residents().entrySet()) {
            if (s.guardJobs().contains(resident.getKey()))
                points += s.guard() * resident.getValue();
            else if (s.captainJobs().contains(resident.getKey()))
                captain = true;
        }
        return points + (captain ? s.captain() : 0);
    }

    public static Title title(SettlementRecord record, SettlementRules rules) {
        List<Integer> expected = rules.strength().expected();
        double share = strength(record, rules) / (double) expected.get(Math.clamp(record.stage(), 0, expected.size() - 1));
        List<Double> shares = rules.strength().titleShares();
        for (int i = 0; i < shares.size(); i++)
            if (share < shares.get(i))
                return Title.values()[i];
        return Title.FORTIFIED;
    }

    public static long upkeep(SettlementRecord record, SettlementRules rules) {
        SettlementRules.Upkeep up = rules.upkeep();
        SettlementRules.Strength s = rules.strength();
        long total = 0;
        for (var resident : record.residents().entrySet()) {
            String job = resident.getKey();
            int each = s.guardJobs().contains(job) ? up.guard() : s.captainJobs().contains(job) ? up.captain()
                    : up.skilledJobs().contains(job) ? up.skilled() : up.everyday();
            total += (long) each * resident.getValue();
        }
        if (record.kind() == SettlementType.Kind.SETTLEMENT)
            total += up.overhead().get(Math.clamp(record.stage(), 0, up.overhead().size() - 1));
        return total;
    }

    public static String band(int prosperity, SettlementRules rules) {
        String[] names = {"Poor", "Modest", "Comfortable", "Prosperous", "Rich"};
        List<Integer> edges = rules.prosperity().bands();
        for (int i = 0; i < edges.size(); i++)
            if (prosperity < edges.get(i))
                return names[i];
        return names[Math.min(edges.size(), names.length - 1)];
    }

    /** From scale_min at 0 prosperity to scale_max at 100: tax yield, trader stock and purses use it. */
    public static double scale(int prosperity, SettlementRules rules) {
        return rules.prosperity().scaleMin() + (rules.prosperity().scaleMax() - rules.prosperity().scaleMin()) * prosperity / 100.0;
    }

    public static String trend(SettlementEconomy economy) {
        if (economy.target == economy.prosperity)
            return "Stable";
        String word = economy.target > economy.prosperity ? "Increasing" : "Falling";
        return economy.rapidDays > 0 ? word + " rapidly" : word;
    }

    public static int foodCount(SettlementEconomy economy) {
        int total = 0;
        for (var entry : economy.stores.entrySet())
            if (isFood(entry.getKey()))
                total += entry.getValue();
        return total;
    }

    private static boolean isFood(Identifier id) {
        return Registries.ITEM.containsId(id) && Registries.ITEM.get(id).getComponents().contains(DataComponentTypes.FOOD);
    }

    // Biggest piles first, one food per resident; whatever is short simply goes uneaten
    private static int eat(SettlementEconomy economy, int residents) {
        List<Map.Entry<Identifier, Integer>> foods = new ArrayList<>();
        for (var entry : economy.stores.entrySet())
            if (isFood(entry.getKey()))
                foods.add(Map.entry(entry.getKey(), entry.getValue()));
        foods.sort(Map.Entry.<Identifier, Integer>comparingByValue(Comparator.reverseOrder()));
        int eaten = 0;
        for (var food : foods) {
            int take = Math.min(food.getValue(), residents - eaten);
            economy.change(food.getKey(), -take);
            eaten += take;
            if (eaten >= residents)
                break;
        }
        return eaten;
    }

    private static int desert(SettlementRecord record, SettlementRules rules) {
        for (String job : rules.strength().guardJobs())
            if (record.residents().getOrDefault(job, 0) > 0) {
                record.changeResident(job, -1);
                return 1;
            }
        return 0;
    }
}
