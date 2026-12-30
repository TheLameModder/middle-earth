package net.sevenstars.middleearth.test;

import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.inventory.SimpleInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.storage.NbtReadView;
import net.minecraft.storage.NbtWriteView;
import net.minecraft.test.TestContext;
import net.minecraft.util.ErrorReporter;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.random.Random;
import net.sevenstars.middleearth.entity.EntitiesME;
import net.sevenstars.middleearth.features.npcs.NpcEntity;
import net.sevenstars.middleearth.features.npcs.jobs.JobKind;
import net.sevenstars.middleearth.features.npcs.jobs.NpcJob;
import net.sevenstars.middleearth.features.npcs.jobs.NpcJobs;
import net.sevenstars.middleearth.features.npcs.jobs.NpcTier;
import net.sevenstars.middleearth.features.npcs.routine.HuntYields;
import net.sevenstars.middleearth.features.npcs.routine.RoutineGame;
import net.sevenstars.middleearth.features.npcs.routine.RoutineStores;
import net.sevenstars.middleearth.features.world.settlement.JobOutput;
import net.sevenstars.middleearth.features.world.settlement.SettlementDays;
import net.sevenstars.middleearth.features.world.settlement.SettlementEconomy;
import net.sevenstars.middleearth.features.world.settlement.SettlementRecord;
import net.sevenstars.middleearth.features.world.settlement.SettlementRules;
import net.sevenstars.middleearth.features.world.settlement.SettlementType;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/** Professions: tiers and their caps, job kinds and work sites, the staffing forms and tier-scaled output. */
public class ProfessionTests {
    private static final Identifier HALL = Identifier.of("middle-earth", "longbeards_hall");
    private static final Identifier EREBOR = Identifier.of("middle-earth", "longbeards.erebor");
    private static final Identifier COBBLE = Identifier.ofVanilla("cobblestone");
    private static final Identifier BERYL = Identifier.of("middle-earth", "raw_beryl");
    private static final int ROLLS = 10_000;

    @GameTest
    public void tierOddsNeverPassTheCap(TestContext context) {
        SettlementType.Staff staff = new SettlementType.Staff(1, List.of(0, 0, 40, 60), Optional.empty());
        Random random = Random.create(7);
        int journeymen = 0;
        for (int i = 0; i < ROLLS; i++) {
            NpcTier tier = staff.roll(random, NpcTier.JOURNEYMAN);
            context.assertTrue(tier != NpcTier.MASTER, "a Journeyman cap never rolls a Master");
            if (tier == NpcTier.JOURNEYMAN)
                journeymen++;
        }
        context.assertEquals(ROLLS, journeymen, "the Master odds fall to the cap");
        double[] shares = staff.shares(NpcTier.JOURNEYMAN);
        context.assertEquals(0.0, shares[NpcTier.MASTER.ordinal()], "no Master share under the cap");
        context.assertEquals(1.0, shares[NpcTier.JOURNEYMAN.ordinal()], "the cap takes it all");
        context.assertEquals(NpcTier.NOVICE, NpcTier.roll(List.of(), random), "no odds: a Novice");
        context.complete();
    }

    @GameTest
    public void staffingDecodesCountsAndTiers(TestContext context) {
        Codec<Map<String, SettlementType.Staff>> codec = Codec.unboundedMap(Codec.STRING, SettlementType.Staff.CODEC);
        var json = JsonParser.parseString("{\"guard\": 2, \"miner\": {\"count\": 3, \"tiers\": [60, 40, 0, 0]}, \"herdsman\": {\"count\": 1, \"herd\": \"goats\"}}");
        Map<String, SettlementType.Staff> staff = codec.parse(JsonOps.INSTANCE, json).getOrThrow();
        context.assertEquals(SettlementType.Staff.of(2), staff.get("guard"), "a bare count is all Novice");
        context.assertEquals(List.of(60, 40, 0, 0), staff.get("miner").tiers(), "the miner's odds");
        context.assertEquals(Optional.of("goats"), staff.get("herdsman").herd(), "the herd");
        context.assertEquals(SettlementType.Staff.ALL_NOVICE, staff.get("herdsman").tiers(), "no odds given: all Novice");
        var encoded = codec.encodeStart(JsonOps.INSTANCE, staff).getOrThrow();
        context.assertEquals(staff, codec.parse(JsonOps.INSTANCE, encoded).getOrThrow(), "the same after a round trip");
        context.complete();
    }

    @GameTest
    public void mastersMakeMoreAndTheirOwnGoods(TestContext context) {
        SettlementType type = type(Map.of("miner", new SettlementType.Staff(2, List.of(0, 0, 0, 100), Optional.empty())), Map.of());
        SettlementRecord record = record(Map.of("miner", 2));
        SettlementEconomy economy = SettlementDays.economyOf(record, SettlementRules.DEFAULT);
        Function<String, JobOutput> outputs = job -> job.equals("miner")
                ? new JobOutput(Map.of(COBBLE, 8), 6, JobOutput.DEFAULT_SCALE, Map.of(BERYL, 1)) : null;
        SettlementDays.Outcome outcome = SettlementDays.runDay(record, type, SettlementRules.DEFAULT, outputs, false);
        context.assertEquals(24L, outcome.production(), "two Masters at twice a Novice's worth");
        context.assertEquals(32, economy.count(COBBLE), "twice the stone");
        context.assertEquals(2, economy.count(BERYL), "a beryl from each Master");
        context.complete();
    }

    @GameTest
    public void capsHoldUnattendedOutputDown(TestContext context) {
        SettlementType type = type(Map.of("miner", new SettlementType.Staff(1, List.of(0, 0, 0, 100), Optional.empty())),
                Map.of("miner", NpcTier.APPRENTICE));
        double[] shares = SettlementDays.tierShares(record(Map.of("miner", 1)), type, "miner");
        context.assertEquals(1.0, shares[NpcTier.APPRENTICE.ordinal()], "held to Apprentice");
        context.assertEquals(1.25, new JobOutput(Map.of(), 1).scale(shares), "an Apprentice's scale");
        context.assertEquals(1.0, SettlementDays.tierShares(record(Map.of("cook", 1)), type, "cook")[0], "an unstaffed job counts as a Novice");
        context.complete();
    }

    @GameTest
    public void onlyCraftersAndTradersNeedAWorkSite(TestContext context) {
        var server = context.getWorld().getServer();
        context.assertTrue(SettlementDays.hasWorkplace(server, "farmer", Set.of()), "a farmer works without a field on the survey");
        context.assertTrue(SettlementDays.hasWorkplace(server, "woodcutter", Set.of()), "and a woodcutter without a wood pile");
        context.assertTrue(!SettlementDays.hasWorkplace(server, "baker", Set.of()), "a baker needs an oven");
        context.assertTrue(!SettlementDays.hasWorkplace(server, "weaver", Set.of()), "a weaver needs a loom");
        context.assertTrue(SettlementDays.hasWorkplace(server, "smith", Set.of("forge")), "a smith with a forge works");
        context.assertTrue(SettlementDays.hasWorkplace(server, "guard", Set.of()), "duties always work");
        context.complete();
    }

    @GameTest
    public void jobsHaveTheirKinds(TestContext context) {
        Map<String, JobKind> expected = Map.of("miner", JobKind.GATHERER, "delver", JobKind.GATHERER, "beekeeper", JobKind.GATHERER,
                "smith", JobKind.CRAFTER, "stonemason", JobKind.CRAFTER, "merchant", JobKind.TRADER, "innkeeper", JobKind.TRADER,
                "lord", JobKind.ADMIN, "quartermaster", JobKind.ADMIN, "guard", JobKind.DUTY);
        expected.forEach((job, kind) -> {
            NpcJob found = NpcJobs.get(context.getWorld().getRegistryManager(), Identifier.of("middle-earth", job));
            context.assertTrue(found != null, job + " is registered");
            context.assertEquals(kind, found.kind(), job + "'s kind");
        });
        context.assertTrue(NpcJobs.get(context.getWorld().getRegistryManager(), Identifier.of("middle-earth", "builder")) == null,
                "building is stonemasons' and woodworkers' work, not a job of its own");
        context.assertEquals(NpcJobs.HERDSMAN.getValue(), NpcJobs.current(Identifier.of("middle-earth", "swineherd")), "swineherds are herdsmen");
        context.assertEquals(NpcJobs.HERDSMAN.getValue(), NpcJobs.current(Identifier.of("middle-earth", "drover")), "and drovers");
        context.assertEquals(NpcJobs.VILLAGER.getValue(), NpcJobs.current(Identifier.of("middle-earth", "labourer")), "labourers are villagers");
        NpcJob villager = NpcJobs.get(NpcJobs.VILLAGER.getValue());
        context.assertEquals(Optional.of("labourer"), villager.titleFor(Identifier.of("middle-earth", "hobgoblin_tribes.gundabad")), "orcs still say labourer");
        context.assertEquals(Optional.empty(), villager.titleFor(EREBOR), "dwarves say villager");
        context.complete();
    }

    @GameTest
    public void tierSurvivesSaving(TestContext context) {
        NpcEntity npc = context.spawnEntity(EntitiesME.NPC, new BlockPos(1, 2, 1));
        npc.setPersistent();
        npc.setTier(NpcTier.JOURNEYMAN);
        var registries = context.getWorld().getRegistryManager();
        NbtWriteView view = NbtWriteView.create(ErrorReporter.EMPTY, registries);
        npc.writeData(view);
        NbtCompound saved = view.getNbt().copy();
        // Read into an npc that never joins the world, so the saved UUID clashes with nothing
        NpcEntity loaded = EntitiesME.NPC.create(context.getWorld(), SpawnReason.LOAD);
        context.assertTrue(loaded != null, "an npc to load into");
        loaded.readData(NbtReadView.create(ErrorReporter.EMPTY, registries, saved));
        context.assertEquals(NpcTier.JOURNEYMAN, loaded.getTier(), "the tier after a save and load");
        npc.discard();
        context.complete();
    }

    private static SettlementType type(Map<String, SettlementType.Staff> stage, Map<String, NpcTier> caps) {
        return new SettlementType(EREBOR, SettlementType.Kind.SETTLEMENT, List.of(HALL), List.of(), Optional.empty(), List.of(),
                SettlementType.NameParts.NONE, Map.of(), List.of(), Map.of(), List.of(stage), caps, List.of(), Map.of(), Map.of());
    }

    @GameTest
    public void huntYieldsComeFromData(TestContext context) {
        List<ItemStack> cow = HuntYields.loadOf(EntityType.COW);
        context.assertEquals(3, cow.size(), "a cow yields meat, hide and bone");
        context.assertTrue(ItemStack.areEqual(cow.getFirst(), new ItemStack(Items.BEEF, 3)), "the beef is carried in hand");
        context.assertTrue(ItemStack.areEqual(cow.get(1), new ItemStack(Items.LEATHER, 2)), "two leather travel with it");
        List<ItemStack> zombie = HuntYields.loadOf(EntityType.ZOMBIE);
        context.assertEquals(1, zombie.size(), "no file: the meat alone");
        context.assertTrue(zombie.getFirst().isOf(RoutineGame.meatOf(EntityType.ZOMBIE)), "the meat its code gives");
        context.complete();
    }

    @GameTest
    public void aStoreTakesWhatFitsItsStacks(TestContext context) {
        SimpleInventory store = new SimpleInventory(2);
        store.setStack(0, new ItemStack(Items.BEEF, 60));
        store.setStack(1, new ItemStack(Items.LEATHER, 64));
        context.assertTrue(RoutineStores.hasRoomFor(store, new ItemStack(Items.BEEF, 3)), "a short beef stack still takes beef");
        context.assertFalse(RoutineStores.hasRoomFor(store, new ItemStack(Items.MUTTON, 2)), "no free slot for mutton");
        store.setStack(0, new ItemStack(Items.BEEF, 64));
        context.assertFalse(RoutineStores.hasRoomFor(store, new ItemStack(Items.BEEF, 1)), "a full beef stack takes no more");
        context.complete();
    }

    private static SettlementRecord record(Map<String, Integer> residents) {
        return new SettlementRecord(UUID.randomUUID(), HALL, HALL, "Test", EREBOR, SettlementType.Kind.SETTLEMENT, 0,
                new BlockPos(0, 64, 0), residents, true);
    }
}
