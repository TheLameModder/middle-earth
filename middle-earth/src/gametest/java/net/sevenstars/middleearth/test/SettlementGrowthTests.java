package net.sevenstars.middleearth.test;

import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.entity.SpawnReason;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.registry.RegistryOps;
import net.minecraft.storage.NbtReadView;
import net.minecraft.storage.NbtWriteView;
import net.minecraft.test.TestContext;
import net.minecraft.text.Text;
import net.minecraft.util.ErrorReporter;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.entity.EntitiesME;
import net.sevenstars.middleearth.features.npcs.NpcEntity;
import net.sevenstars.middleearth.features.npcs.jobs.NpcJobs;
import net.sevenstars.middleearth.features.world.registry.WorldRegistries;
import net.sevenstars.middleearth.features.world.settlement.Demand;
import net.sevenstars.middleearth.features.world.settlement.JobOutput;
import net.sevenstars.middleearth.features.world.settlement.SettlementDays;
import net.sevenstars.middleearth.features.world.settlement.SettlementEconomy;
import net.sevenstars.middleearth.features.world.settlement.SettlementNeeds;
import net.sevenstars.middleearth.features.world.settlement.SettlementRecord;
import net.sevenstars.middleearth.features.world.settlement.SettlementRules;
import net.sevenstars.middleearth.features.world.settlement.SettlementTrade;
import net.sevenstars.middleearth.features.world.settlement.SettlementType;
import net.sevenstars.middleearth.features.world.settlement.SettlementWork;
import net.sevenstars.middleearth.resources.datas.structure_features.StructureFeatureData;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * The settlement's growth: half-made goods carried over, whole stacks with components, a type's own job outputs, the
 * needs check and its demands, the steward's trade switch, saving the work in progress, the stores format, NPCs
 * with retired or unknown jobs, converters using their inputs, and garrisons fed by trade.
 */
public class SettlementGrowthTests {
    private static final Identifier HALL = Identifier.of("middle-earth", "longbeards_hall");
    private static final Identifier EREBOR = Identifier.of("middle-earth", "longbeards.erebor");
    private static final Identifier COBBLE = Identifier.ofVanilla("cobblestone");
    private static final Identifier BREAD = Identifier.ofVanilla("bread");
    private static final Identifier POTION = Identifier.ofVanilla("potion");
    private static final Identifier GLASS = Identifier.ofVanilla("glass_bottle");
    private static final Identifier MUTTON = Identifier.ofVanilla("mutton");
    private static final Identifier COOKED_MUTTON = Identifier.ofVanilla("cooked_mutton");
    private static final Identifier RAW_MEAT = Identifier.of("c", "foods/raw_meat");
    private static final int LIVE_TICKS = 15;

    @GameTest
    public void smallSharesAddUpOverDays(TestContext context) {
        SettlementRecord record = record(Map.of("miner", 1));
        SettlementEconomy economy = SettlementDays.economyOf(record, SettlementRules.DEFAULT);
        Function<String, JobOutput> outputs = job -> job.equals("miner")
                ? new JobOutput(Map.of(COBBLE, 1), 1, List.of(0.4), Map.of()) : null;
        int[] counts = new int[5];
        for (int day = 0; day < counts.length; day++) {
            SettlementDays.runDay(record, null, SettlementRules.DEFAULT, outputs, false);
            counts[day] = economy.count(COBBLE);
        }
        context.assertEquals(0, counts[1], "0.8 of a stone is not a stone yet");
        context.assertEquals(1, counts[2], "the third day finishes one");
        context.assertEquals(2, counts[4], "two in five days, as 0.4 a day comes to");
        context.complete();
    }

    @GameTest
    public void stacksKeepTheirComponents(TestContext context) {
        SettlementRecord record = record(Map.of("brewer", 2));
        SettlementEconomy economy = SettlementDays.economyOf(record, SettlementRules.DEFAULT);
        ItemStack brew = new ItemStack(Items.POTION, 2);
        brew.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Stout"));
        Function<String, JobOutput> outputs = job -> job.equals("brewer")
                ? new JobOutput(Map.of(), 6, JobOutput.DEFAULT_SCALE, Map.of(), List.of(brew), List.of()) : null;
        SettlementDays.runDay(record, null, SettlementRules.DEFAULT, outputs, false);
        context.assertEquals(4, economy.count(POTION), "two brewers, two each, in the copy");
        context.assertEquals(1, economy.work.lots().size(), "one lot waiting for the chests");
        SettlementWork.Lot lot = economy.work.lots().getFirst();
        context.assertEquals(4, lot.count(), "of four");
        context.assertTrue(ItemStack.areItemsAndComponentsEqual(lot.stack(), brew), "with the name kept");
        context.assertTrue(economy.pending.isEmpty(), "and none as plain items");
        context.complete();
    }

    @GameTest
    public void aTypeCanNameItsOwnJobOutput(TestContext context) {
        SettlementType type = type(Map.of("brewer", SettlementType.Staff.of(1)), Map.of(), Map.of("brewer", "brewer_longbeard"));
        context.assertEquals("brewer_longbeard", type.outputKey(0, "brewer"), "the type's own entry");
        context.assertEquals("smith", type.outputKey(0, "smith"), "others keep their own");
        SettlementRecord record = record(Map.of("brewer", 1));
        SettlementEconomy economy = SettlementDays.economyOf(record, SettlementRules.DEFAULT);
        Function<String, JobOutput> outputs = job -> switch (job) {
            case "brewer" -> new JobOutput(Map.of(COBBLE, 1), 1);
            case "brewer_longbeard" -> new JobOutput(Map.of(GLASS, 3), 1);
            default -> null;
        };
        SettlementDays.runDay(record, type, SettlementRules.DEFAULT, outputs, false);
        context.assertEquals(3, economy.count(GLASS), "made from the type's entry");
        context.assertEquals(0, economy.count(COBBLE), "not the plain one");
        context.complete();
    }

    @GameTest
    public void theLongbeardBrewerDataLoads(TestContext context) {
        var registries = context.getWorld().getRegistryManager();
        SettlementType hall = registries.getOrThrow(WorldRegistries.SETTLEMENT_TYPE).get(HALL);
        context.assertTrue(hall != null, "the Longbeard type loads");
        context.assertEquals("brewer_longbeard", hall.outputKey(1, "brewer"), "its brewer makes the Longbeard brews");
        var outputs = registries.getOrThrow(WorldRegistries.JOB_OUTPUT);
        JobOutput plain = outputs.get(Identifier.of("middle-earth", "brewer"));
        JobOutput longbeard = outputs.get(Identifier.of("middle-earth", "brewer_longbeard"));
        context.assertTrue(plain != null && longbeard != null, "both brewer outputs load");
        context.assertEquals(1, plain.stacks().size(), "the plain brewer's stout");
        context.assertTrue(plain.masterStacks().isEmpty(), "and no master brew");
        context.assertEquals(1, longbeard.masterStacks().size(), "the Longbeard master's malt");
        context.assertFalse(longbeard.masterStacks().getFirst().getComponents().isEmpty(), "with its brew");
        context.complete();
    }

    @GameTest
    public void runningLowPostsADemandAndRefillingClosesIt(TestContext context) {
        Identifier food = SettlementNeeds.FOOD;
        SettlementType type = type(Map.of("guard", SettlementType.Staff.of(4)), Map.of(food, 4), Map.of());
        SettlementRecord record = record(Map.of("guard", 4));
        SettlementEconomy economy = SettlementDays.economyOf(record, SettlementRules.DEFAULT);
        SettlementDays.runDay(record, type, SettlementRules.DEFAULT, job -> null, job -> true, false, 0);
        List<SettlementNeeds.Need> needs = SettlementNeeds.check(record, type, economy, SettlementNeeds.REGISTRY);
        context.assertEquals(SettlementNeeds.Status.STARVING, needs.getFirst().status(), "nothing made, nothing stored");
        List<Demand> demands = economy.work.demands().byPriority(SettlementRules.DEFAULT.growth()::priority);
        context.assertEquals(1, demands.size(), "one food demand");
        context.assertEquals(Demand.Kind.FOOD, demands.getFirst().kind(), "the first demand is food");
        context.assertEquals(4, demands.getFirst().amount(), "a day's food");
        economy.change(BREAD, 12);
        SettlementDays.runDay(record, type, SettlementRules.DEFAULT, job -> null, job -> true, false, 24_000);
        context.assertEquals(0, economy.work.demands().size(), "8 bread left after eating covers the day, so it closes");
        context.assertFalse(SettlementNeeds.stageUpMissing(record, SettlementRules.DEFAULT.growth(), economy.work.prosperousDays(),
                SettlementNeeds.check(record, type, economy, SettlementNeeds.REGISTRY)).isEmpty(), "not sustained, so no stage-up");
        context.complete();
    }

    @GameTest
    public void stewardedSettlementsTradeOnlyWhenSwitchedOn(TestContext context) {
        SettlementRecord npcRun = record(Map.of("guard", 1));
        SettlementDays.economyOf(npcRun, SettlementRules.DEFAULT);
        context.assertTrue(SettlementTrade.trades(npcRun), "an NPC-run settlement trades");
        SettlementRecord stewarded = record(Map.of("guard", 1));
        SettlementEconomy economy = SettlementDays.economyOf(stewarded, SettlementRules.DEFAULT);
        stewarded.setSteward(UUID.randomUUID());
        context.assertFalse(SettlementTrade.trades(stewarded), "a stewarded one is off until switched on");
        economy.stewardTrade = true;
        context.assertTrue(SettlementTrade.trades(stewarded), "and trades once it is");
        var ops = RegistryOps.of(JsonOps.INSTANCE, context.getWorld().getRegistryManager());
        SettlementEconomy loaded = SettlementEconomy.CODEC.parse(ops, SettlementEconomy.CODEC.encodeStart(ops, economy).getOrThrow()).getOrThrow();
        context.assertTrue(loaded.stewardTrade, "the switch is saved");
        context.complete();
    }

    @GameTest
    public void workInProgressSavesAndLoads(TestContext context) {
        SettlementRecord record = record(Map.of("miner", 1));
        SettlementEconomy economy = SettlementDays.economyOf(record, SettlementRules.DEFAULT);
        economy.work.finish("miner/minecraft:cobblestone", 0.75);
        ItemStack brew = new ItemStack(Items.POTION);
        brew.set(DataComponentTypes.CUSTOM_NAME, Text.literal("Stout"));
        economy.addStack(brew, 3);
        economy.work.newDay(Set.of(SettlementNeeds.FOOD));
        economy.work.made(SettlementNeeds.FOOD, 5);
        economy.work.setProsperousDays(2);
        economy.work.demands().post(Demand.Kind.FOOD, Optional.of(SettlementNeeds.FOOD), 3, 3, BlockPos.ORIGIN, "needs", 10,
                SettlementRules.DEFAULT.growth()::priority);
        var ops = RegistryOps.of(JsonOps.INSTANCE, context.getWorld().getRegistryManager());
        var saved = SettlementEconomy.CODEC.encodeStart(ops, economy).getOrThrow();
        SettlementEconomy loaded = SettlementEconomy.CODEC.parse(ops, saved).getOrThrow();
        context.assertTrue(economy.equals(loaded), "the same after a round trip");
        context.assertEquals(5, loaded.work.madeOver(SettlementNeeds.FOOD), "the production window");
        context.complete();
    }

    @GameTest
    public void bedStoresReadAsWorkshops(TestContext context) {
        String json = """
                {"beds": [{"pos": [1, 0, 1], "store": [2, 0, 1]}],
                 "stores": [{"pos": [5, 0, 5], "kind": "stockroom", "goods": ["middle-earth:goods/stone"]},
                            {"pos": [6, 0, 5], "kind": "slot"}]}""";
        StructureFeatureData data = StructureFeatureData.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
        List<StructureFeatureData.Store> stores = data.allStores();
        context.assertEquals(3, stores.size(), "two listed and the bed's");
        context.assertTrue(stores.stream().anyMatch(s -> s.pos().equals(new BlockPos(2, 0, 1)) && s.kind() == StructureFeatureData.Store.Kind.WORKSHOP),
                "the bed's store is a workshop");
        context.assertEquals(2, (int) stores.stream().filter(s -> s.kind().holdsGoods()).count(), "a slot holds no goods yet");
        context.complete();
    }

    @GameTest
    public void retiredAndUnknownJobsLoadSafely(TestContext context) {
        var registries = context.getWorld().getRegistryManager();
        NpcEntity npc = context.spawnEntity(EntitiesME.NPC, new BlockPos(1, 2, 1));
        npc.setPersistent();
        NbtWriteView view = NbtWriteView.create(ErrorReporter.EMPTY, registries);
        npc.writeData(view);
        NbtCompound saved = view.getNbt().copy();
        npc.discard();
        context.assertEquals(NpcJobs.VILLAGER.getValue(), loadedJob(context, saved, "middle-earth:labourer"), "a labourer loads as a villager");
        context.assertEquals(NpcJobs.HERDSMAN.getValue(), loadedJob(context, saved, "middle-earth:drover"), "a drover as a herdsman");
        NpcEntity stray = context.spawnEntity(EntitiesME.NPC, new BlockPos(1, 2, 1));
        // A classless npc removes itself where no biome gives it one, and a monster-group mob with no player near despawns
        stray.prepareNpcIdentifier(Identifier.of("middle-earth", "longbeards.erebor.militia"));
        stray.setPersistent();
        stray.setJob(Identifier.of("middle-earth", "no_such_job"));
        context.assertTrue(stray.getJob() == null, "an unknown job is no job");
        stray.getRoutine();
        context.runAtTick(LIVE_TICKS, () -> {
            context.assertTrue(stray.isAlive(), "it lives through its ticks");
            stray.discard();
            context.complete();
        });
    }

    @GameTest
    public void aCookMakesInProportionToItsRawFood(TestContext context) {
        SettlementRecord record = record(Map.of("cook", 1));
        SettlementEconomy economy = SettlementDays.economyOf(record, SettlementRules.DEFAULT);
        economy.change(MUTTON, 2);
        Function<String, JobOutput> outputs = job -> job.equals("cook") ? cook() : null;
        SettlementDays.Outcome outcome = SettlementDays.runDay(record, null, SettlementRules.DEFAULT, outputs, false);
        context.assertEquals(0, economy.count(MUTTON), "the cook used both");
        context.assertEquals(4, economy.count(COOKED_MUTTON) + outcome.eaten(), "half its raw food, half its 8 meals");
        context.complete();
    }

    @GameTest
    public void aCookUsesWhatTodaysTrappersBrought(TestContext context) {
        SettlementRecord record = record(Map.of("cook", 1, "trapper", 1));
        SettlementEconomy economy = SettlementDays.economyOf(record, SettlementRules.DEFAULT);
        Function<String, JobOutput> outputs = job -> switch (job) {
            case "cook" -> cook();
            case "trapper" -> new JobOutput(Map.of(MUTTON, 4), 5);
            default -> null;
        };
        SettlementDays.Outcome outcome = SettlementDays.runDay(record, null, SettlementRules.DEFAULT, outputs, false);
        context.assertEquals(0, economy.count(MUTTON), "the catch went into the pot");
        context.assertEquals(8, economy.count(COOKED_MUTTON) + outcome.eaten(), "a full day's meals");
        context.complete();
    }

    @GameTest
    public void aGarrisonKeepsItsStartingProsperity(TestContext context) {
        SettlementRecord record = record(Map.of("guard", 2, "lord", 1));
        SettlementEconomy economy = SettlementDays.economyOf(record, SettlementRules.DEFAULT);
        Function<String, JobOutput> outputs = job -> null;
        context.assertTrue(SettlementDays.isGarrison(record, null, outputs), "no food job: a garrison");
        int hungry = SettlementDays.target(record, null, SettlementRules.DEFAULT).total();
        economy.change(BREAD, 1000);
        int fed = SettlementDays.target(record, null, SettlementRules.DEFAULT).total();
        economy.change(BREAD, -1000);
        int floor = Math.min(SettlementRules.DEFAULT.prosperity().start(), fed);
        context.assertTrue(hungry < fed, "an empty larder lowers the plain target");
        context.assertEquals(Math.max(hungry, floor), SettlementDays.targetFor(record, null, SettlementRules.DEFAULT, outputs),
                "hunger alone holds a garrison at its starting prosperity");
        SettlementRecord cooks = record(Map.of("cook", 1));
        context.assertTrue(!SettlementDays.isGarrison(cooks, null, job -> cook()), "a cook makes it a settlement that feeds itself");
        context.assertEquals(SettlementDays.target(cooks, null, SettlementRules.DEFAULT).total(),
                SettlementDays.targetFor(cooks, null, SettlementRules.DEFAULT, job -> cook()), "no floor once it has a food job");
        context.complete();
    }

    private static JobOutput cook() {
        return new JobOutput(Map.of(COOKED_MUTTON, 8), 6, JobOutput.DEFAULT_SCALE, Map.of(), List.of(), List.of(),
                List.of(new JobOutput.Use(List.of(RAW_MEAT), 4)), false);
    }

    private static Identifier loadedJob(TestContext context, NbtCompound saved, String job) {
        NbtCompound copy = saved.copy();
        copy.putString("Role", job);
        NpcEntity loaded = EntitiesME.NPC.create(context.getWorld(), SpawnReason.LOAD);
        context.assertTrue(loaded != null, "an npc to load into");
        loaded.readData(NbtReadView.create(ErrorReporter.EMPTY, context.getWorld().getRegistryManager(), copy));
        return loaded.getJobId();
    }

    private static SettlementType type(Map<String, SettlementType.Staff> stage, Map<Identifier, Integer> needs, Map<String, String> outputs) {
        return new SettlementType(EREBOR, SettlementType.Kind.SETTLEMENT, List.of(HALL), List.of(), Optional.empty(), List.of(),
                SettlementType.NameParts.NONE, Map.of(), List.of(), Map.of(), List.of(stage), Map.of(), List.of(needs), outputs, Map.of());
    }

    private static SettlementRecord record(Map<String, Integer> residents) {
        return new SettlementRecord(UUID.randomUUID(), HALL, HALL, "Test", EREBOR, SettlementType.Kind.SETTLEMENT, 0,
                new BlockPos(0, 64, 0), residents, true);
    }
}
