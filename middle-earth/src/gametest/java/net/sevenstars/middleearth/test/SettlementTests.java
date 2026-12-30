package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.nbt.NbtOps;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnReason;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.storage.NbtReadView;
import net.minecraft.storage.NbtWriteView;
import net.minecraft.util.ErrorReporter;
import net.minecraft.util.math.BlockBox;
import net.minecraft.structure.StructureStart;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.npcs.routine.RoutineSite;
import net.sevenstars.middleearth.features.npcs.routine.RoutineSites;
import net.sevenstars.middleearth.features.world.settlement.ConverterInputs;
import net.sevenstars.middleearth.features.world.settlement.JobOutput;
import net.sevenstars.middleearth.features.world.settlement.SettlementDays;
import net.sevenstars.middleearth.features.world.settlement.SettlementEconomy;
import net.sevenstars.middleearth.features.world.settlement.SettlementNeeds;
import net.sevenstars.middleearth.features.world.settlement.SettlementProperty;
import net.sevenstars.middleearth.features.world.settlement.SettlementRules;
import net.sevenstars.middleearth.features.world.structure.StandFill;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.ChunkSectionPos;
import net.minecraft.world.gen.chunk.ChunkGenerator;
import net.minecraft.world.gen.structure.Structure;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import net.sevenstars.middleearth.features.world.registry.WorldDataValidator;
import net.sevenstars.middleearth.features.world.settlement.SettlementRecord;
import net.sevenstars.middleearth.features.world.settlement.SettlementTicks;
import net.sevenstars.middleearth.features.world.settlement.SettlementType;
import net.sevenstars.middleearth.features.world.settlement.Settlements;
import net.sevenstars.middleearth.features.world.registry.WorldRegistries;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Consumer;

/** World Update stage 1a tests: settlement records. */
public class SettlementTests {
    private static final Identifier CAMP = Identifier.of("middle-earth", "gundabad_camp");
    private static final Identifier TOWER = Identifier.of("middle-earth", "gundabad_watch_tower");
    private static final Identifier GUNDABAD = Identifier.of("middle-earth", "hobgoblin_tribes.gundabad");
    private static final Identifier HALL = Identifier.of("middle-earth", "longbeards_hall");
    private static final Identifier HOLD = Identifier.of("middle-earth", "longbeards_hold");
    private static final Identifier DEEP = Identifier.of("middle-earth", "longbeards_deep");
    private static final String START_CENSUS = "middleearth.startCensus";
    private static final int HOLD_STAGE = 3, DEEP_STAGE = 4;
    // One spot per start, x and z alike, far enough apart that no two starts share a chunk
    // The camp's is clear of the flat test world's villages, whose beds a survey would count
    private static final int[] CAMP_SURVEY_SPOTS = {32000};
    private static final int[] HALL_SPOTS = {33000};
    private static final int[] HOLD_SPOTS = {34000, 36000, 38000, 40000, 42000};
    private static final int[] DEEP_SPOTS = {46000, 48000, 50000};
    private static final int SURVEY_RADIUS_CHUNKS = 10;
    private static final Logger LOG = LoggerFactory.getLogger("middle-earth-test");

    @GameTest(maxTicks = 400)
    public void placedStructuresGetRecords(TestContext context) {
        ServerWorld world = context.getWorld();
        int x = 30000, z = 30000;
        loadChunks(world, x, z, 10);
        place(world, CAMP, x, z);
        place(world, TOWER, x + 96, z);
        context.waitAndRun(5, () -> {
            place(world, CAMP, x, z);
            context.waitAndRun(5, () -> {
                List<SettlementRecord> records = Settlements.nearby(world, x, z);
                List<SettlementRecord> camps = records.stream().filter(r -> r.type().equals(CAMP)).toList();
                List<SettlementRecord> towers = records.stream().filter(r -> r.type().equals(TOWER)).toList();
                context.assertEquals(1, camps.size(), "camp records after placing twice");
                context.assertEquals(1, towers.size(), "tower records");
                SettlementRecord camp = camps.getFirst();
                SettlementType type = Settlements.typeOf(world.getServer(), camp);
                context.assertTrue(type != null && type.names().contains(camp.name()), "camp name from the pool: " + camp.name());
                context.assertEquals(SettlementType.Kind.SETTLEMENT, camp.kind(), "camp kind");
                context.assertEquals(GUNDABAD, camp.faction(), "camp faction");
                context.assertEquals(0, camp.stage(), "camp stage");
                context.assertTrue(SettlementTicks.scheduler(world).entry(camp.id()) != null, "camp on the daily tick schedule");
                SettlementRecord tower = towers.getFirst();
                context.assertEquals(SettlementType.Kind.OUTPOST, tower.kind(), "tower kind");
                context.assertEquals("", tower.name(), "tower name");
                context.assertEquals(0.0, Settlements.claimRadius(world, tower), "tower claim");
                context.complete();
            });
        });
    }

    @GameTest
    public void overlappingClaimsSplitHalfway(TestContext context) {
        ServerWorld world = context.getWorld();
        int x = 100000 + world.getRandom().nextInt(4000) * 2048, z = 100000;
        SettlementRecord west = record(x, z);
        SettlementRecord east = record(x + 80, z);
        Settlements.put(world, west);
        Settlements.put(world, east);
        context.assertEquals(40.0, Settlements.claimRadius(world, west), "west claim radius");
        context.assertEquals(40.0, Settlements.claimRadius(world, east), "east claim radius");
        context.assertEquals(west.id(), idAt(world, x + 30, z), "claim at +30");
        context.assertEquals(east.id(), idAt(world, x + 50, z), "claim at +50");
        context.assertEquals(west.id(), idAt(world, x - 60, z), "claim at -60");
        context.assertTrue(Settlements.claimAt(world, x - 70, z) == null, "no claim at -70");
        context.complete();
    }

    @GameTest
    public void recordSurvivesSaveAndLoad(TestContext context) {
        SettlementRecord record = record(5, 7);
        var encoded = SettlementRecord.CODEC.encodeStart(NbtOps.INSTANCE, record).getOrThrow();
        SettlementRecord decoded = SettlementRecord.CODEC.parse(NbtOps.INSTANCE, encoded).getOrThrow();
        context.assertEquals(record, decoded, "record after save and load");
        context.complete();
    }

    @GameTest
    public void namesRunHandMadeThenJoinedThenNumbered(TestContext context) {
        SettlementType type = new SettlementType(GUNDABAD, SettlementType.Kind.SETTLEMENT, List.of(CAMP), List.of(), Optional.empty(),
                List.of("Kazrak"), new SettlementType.NameParts(List.of("Ka", "Zu"), List.of("zrak", "rok")), Map.of(),
                List.of(), Map.of(), List.of(), Map.of(), List.of(), Map.of(), Map.of());
        UUID id = UUID.randomUUID();
        context.assertEquals("Kazrak", Settlements.chooseName(type, CAMP, Set.of(), id), "hand-made first");
        String joined = Settlements.chooseName(type, CAMP, Set.of("Kazrak"), id);
        context.assertTrue(Set.of("Karok", "Zuzrak", "Zurok").contains(joined), "joined name, not the hand-made one: " + joined);
        context.assertEquals("Kazrak II", Settlements.chooseName(type, CAMP, Set.of("Kazrak", "Karok", "Zuzrak", "Zurok"), id), "numeral last");
        context.assertEquals("Kazrak III", Settlements.chooseName(type, CAMP, Set.of("Kazrak", "Karok", "Zuzrak", "Zurok", "Kazrak II"), id), "next numeral");
        String afterPlayer = Settlements.chooseName(type, CAMP, Set.of("kazrak", "KAROK", "Zuzrak"), id);
        context.assertEquals("Zurok", afterPlayer, "names taken by players or other types are skipped, ignoring case");
        context.complete();
    }

    @GameTest
    public void playerNamesAreReservedWorldWide(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        String name = "Testmere " + Long.toString(System.nanoTime(), 36);
        Identifier player = Identifier.of("middle-earth-test", "player");
        context.assertTrue(!Settlements.nameTaken(server, name), "fresh name free");
        context.assertTrue(Settlements.reserveName(server, player, name), "first reserve");
        context.assertTrue(Settlements.nameTaken(server, name.toUpperCase()), "taken, ignoring case");
        context.assertTrue(!Settlements.reserveName(server, player, name.toLowerCase()), "second reserve refused");
        context.complete();
    }

    @GameTest
    public void settlementTypesAreValid(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        for (String error : WorldDataValidator.validate(server.getRegistryManager()))
            context.assertTrue(!error.contains("data/middle-earth/middle-earth/settlement_type/"), "settlement type error: " + error);
        context.assertTrue(server.getRegistryManager().getOrThrow(WorldRegistries.SETTLEMENT_TYPE).size() >= 4, "settlement types loaded");
        context.complete();
    }

    // A filled template stand inside a piece is claimed and loses its tag; a player's stand and one outside stay unowned
    @GameTest
    public void surveyClaimsTemplateStandsOnly(TestContext context) {
        ServerWorld world = context.getWorld();
        ArmorStandEntity template = context.spawnEntity(EntityType.ARMOR_STAND, new BlockPos(1, 1, 1));
        template.addCommandTag(StandFill.TEMPLATE_STAND);
        ArmorStandEntity players = context.spawnEntity(EntityType.ARMOR_STAND, new BlockPos(3, 1, 1));
        ArmorStandEntity outside = context.spawnEntity(EntityType.ARMOR_STAND, new BlockPos(1, 1, 6));
        outside.addCommandTag(StandFill.TEMPLATE_STAND);
        BlockPos from = context.getAbsolutePos(new BlockPos(0, 0, 0));
        BlockPos to = context.getAbsolutePos(new BlockPos(4, 3, 3));
        UUID settlement = UUID.randomUUID();
        int claimed = SettlementProperty.claimTemplateStands(world, List.of(BlockBox.create(from, to), BlockBox.create(from, to)), settlement);
        context.assertTrue(claimed == 1, "claimed " + claimed + " stands, expected 1");
        context.assertTrue(SettlementProperty.owner(template).filter(settlement::equals).isPresent(), "the template stand was not claimed");
        context.assertFalse(template.getCommandTags().contains(StandFill.TEMPLATE_STAND), "the claimed stand kept its template tag");
        context.assertTrue(SettlementProperty.owner(players).isEmpty(), "a player's stand was claimed");
        context.assertTrue(SettlementProperty.owner(outside).isEmpty() && outside.getCommandTags().contains(StandFill.TEMPLATE_STAND),
                "a stand outside the pieces was claimed");
        context.complete();
    }

    // A tagged stand that loads after the survey is claimed from its chunk's structure references; one outside stays unowned
    @GameTest(maxTicks = 400)
    public void lateLoadedStandIsClaimedFromItsChunk(TestContext context) {
        ServerWorld world = context.getWorld();
        int x = 31000, z = 31000;
        loadChunks(world, x, z, 10);
        StructureStart start = generate(world, CAMP, x, z);
        context.assertTrue(start != null, "the camp planned no pieces");
        context.waitAndRun(10, () -> {
            SettlementRecord camp = Settlements.forStart(world, start);
            context.assertTrue(camp != null, "the camp has no record");
            BlockPos inside = start.getChildren().getFirst().getBoundingBox().getCenter();
            ArmorStandEntity stand = templateStand(world, inside);
            ArmorStandEntity outside = templateStand(world, inside.add(0, 0, 400));
            // claimFromChunk reads only loaded chunks and waits on an unloaded start chunk; the start's own chunk may
            // have unloaded during the wait, so it is loaded again here, as a player nearby would hold it
            world.getChunk(start.getPos().x, start.getPos().z);
            context.assertEquals(SettlementProperty.Outcome.DONE, SettlementProperty.claimFromChunk(world, stand), "claim outcome");
            context.assertTrue(SettlementProperty.owner(stand).filter(camp.id()::equals).isPresent(), "the late stand was not claimed by the camp");
            context.assertFalse(stand.getCommandTags().contains(StandFill.TEMPLATE_STAND), "the claimed stand kept its tag");
            SettlementProperty.claimFromChunk(world, outside);
            context.assertTrue(SettlementProperty.owner(outside).isEmpty(), "a stand outside any settlement was claimed");
            context.complete();
        });
    }

    private static ArmorStandEntity templateStand(ServerWorld world, BlockPos pos) {
        world.getChunk(pos.getX() >> 4, pos.getZ() >> 4);
        ArmorStandEntity stand = EntityType.ARMOR_STAND.create(world, SpawnReason.STRUCTURE);
        stand.refreshPositionAndAngles(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, 0, 0);
        stand.addCommandTag(StandFill.TEMPLATE_STAND);
        world.spawnEntity(stand);
        return stand;
    }

    // The owner is saved with the stand
    @GameTest
    public void standOwnerSurvivesSaveAndLoad(TestContext context) {
        ArmorStandEntity stand = context.spawnEntity(EntityType.ARMOR_STAND, new BlockPos(1, 1, 1));
        UUID settlement = UUID.randomUUID();
        SettlementProperty.claim(stand, settlement);
        NbtWriteView out = NbtWriteView.create(ErrorReporter.EMPTY, context.getWorld().getRegistryManager());
        stand.writeData(out);
        ArmorStandEntity copy = EntityType.ARMOR_STAND.create(context.getWorld(), SpawnReason.LOAD);
        copy.readData(NbtReadView.create(ErrorReporter.EMPTY, context.getWorld().getRegistryManager(), out.getNbt()));
        context.assertTrue(SettlementProperty.owner(copy).filter(settlement::equals).isPresent(), "the stand's owner was lost on reload");
        context.complete();
    }

    private static SettlementRecord record(int x, int z) {
        return new SettlementRecord(UUID.randomUUID(), CAMP, CAMP, "Test", GUNDABAD, SettlementType.Kind.SETTLEMENT,
                0, new BlockPos(x, 64, z), Map.of("guard", 2), false);
    }

    private static UUID idAt(ServerWorld world, int x, int z) {
        SettlementRecord record = Settlements.claimAt(world, x, z);
        return record == null ? null : record.id();
    }

    // What a survey counts is what the settlement's record keeps
    @GameTest(maxTicks = 400)
    public void campRecordKeepsItsSurvey(TestContext context) {
        surveyFrom(context, context.getWorld(), CAMP, CAMP_SURVEY_SPOTS, 0, record -> {
            context.assertEquals(2, record.beds(), "a camp's beds");
            context.assertTrue(record.residentsCounted(), "the camp's residents were not counted");
        });
    }

    // Generated Longbeard starts as their first survey counts them. They are dug deeper than the flat test world and
    // load hundreds of chunks, so they run in Middle-earth, only with -Dmiddleearth.startCensus=true
    @GameTest(maxTicks = 4800)
    public void hallSurveysAsAGarrisonCamp(TestContext context) {
        if (!Boolean.getBoolean(START_CENSUS)) {
            context.complete();
            return;
        }
        surveyedStarts(context, HALL, HALL_SPOTS, record -> {
            context.assertEquals(0, record.stage(), "a hall surveys as a camp");
            context.assertEquals(3, record.beds(), "a hall's beds");
            context.assertEquals(Map.of("guard", 2, "lord", 1), record.residents(), "a hall houses its guards and lord");
        });
    }

    @GameTest(maxTicks = 4800)
    public void holdsSurveyAsHolds(TestContext context) {
        if (!Boolean.getBoolean(START_CENSUS)) {
            context.complete();
            return;
        }
        surveyedStarts(context, HOLD, HOLD_SPOTS,
                record -> context.assertEquals(HOLD_STAGE, record.stage(), "a hold's structure stage outranks its bed count"));
    }

    @GameTest(maxTicks = 4800)
    public void deepsSurveyAsDeeps(TestContext context) {
        if (!Boolean.getBoolean(START_CENSUS)) {
            context.complete();
            return;
        }
        surveyedStarts(context, DEEP, DEEP_SPOTS,
                record -> context.assertEquals(DEEP_STAGE, record.stage(), "a deep's structure stage outranks its bed count"));
    }

    // Generates and surveys each start in turn, the next only once the last is checked. Each start's own checks run, then
    // what the survey guarantees every Longbeard start; rooms differ from start to start, so beds and residents are logged
    private static void surveyedStarts(TestContext context, Identifier structure, int[] spots, Consumer<SettlementRecord> checks) {
        ServerWorld world = context.getWorld().getServer().getWorld(DimensionRegistryME.ME_WORLD_KEY);
        context.assertTrue(world != null, "the test server has no Middle-earth dimension");
        surveyFrom(context, world, structure, spots, 0, record -> {
            checks.accept(record);
            assertSurveyed(context, world.getServer(), structure, record);
        });
    }

    private static void surveyFrom(TestContext context, ServerWorld world, Identifier structure, int[] spots, int index, Consumer<SettlementRecord> checks) {
        if (index == spots.length) {
            context.complete();
            return;
        }
        int spot = spots[index];
        loadChunks(world, spot, spot, SURVEY_RADIUS_CHUNKS);
        StructureStart start = generate(world, structure, spot, spot);
        context.assertTrue(start != null, structure + " planned no pieces at " + spot);
        // held through the wait, so the survey finds the start and its references as they were placed
        List<ChunkPos> covered = start.getBoundingBox().streamChunkPos().toList();
        covered.forEach(in -> world.setChunkForced(in.x, in.z, true));
        context.waitAndRun(10, () -> {
            covered.forEach(in -> world.getChunk(in.x, in.z));
            BlockPos inside = start.getChildren().getFirst().getBoundingBox().getCenter();
            context.assertTrue(world.getStructureAccessor().getStructureContaining(inside, entry -> true).getStructure() == start.getStructure(),
                    structure + " isn't the structure found at its own first piece");
            RoutineSite site = RoutineSites.forManager(world, inside);
            context.assertTrue(site != null, structure + " gave no site to survey");
            SettlementRecord record = Settlements.forStart(world, start);
            context.assertTrue(record != null, structure + " has no record");
            context.assertEquals(site.getBeds().size(), record.beds(), "the record holds the beds its survey found");
            checks.accept(record);
            logStart(world.getServer(), structure, spot, record);
            covered.forEach(in -> world.setChunkForced(in.x, in.z, false));
            surveyFrom(context, world, structure, spots, index + 1, checks);
        });
    }

    private static void assertSurveyed(TestContext context, MinecraftServer server, Identifier structure, SettlementRecord record) {
        context.assertTrue(record.residentsCounted(), structure + "'s residents were not counted");
        context.assertEquals(SettlementType.Kind.SETTLEMENT, record.kind(), structure + " is a settlement");
        context.assertEquals(1, record.residents().getOrDefault("lord", 0), structure + " has one lord");
        context.assertTrue(record.residents().getOrDefault("guard", 0) >= 1, structure + " has no guard");
        Map<String, Integer> housed = new HashMap<>();
        record.staff().bedJobs().values().forEach(job -> housed.merge(job, 1, Integer::sum));
        housed.forEach((job, beds) -> context.assertTrue(record.residents().getOrDefault(job, 0) >= beds,
                structure + " gave " + job + " a bed its count leaves out"));
        context.assertTrue(record.staff().workplaces().contains("hearth"), structure + " has no hearth: " + record.staff().workplaces());
        Registry<JobOutput> outputs = server.getRegistryManager().getOrThrow(WorldRegistries.JOB_OUTPUT);
        record.residents().keySet().forEach(job -> assertFed(context, structure, record, outputs, job));
        boolean feedsItself = record.residents().keySet().stream().anyMatch(job -> Settlements.isFoodJob(outputs.get(MiddleEarth.id(job))));
        if (!feedsItself)
            context.assertEquals(0, foodMadeUnattended(server, record, outputs), structure + " has no food job but made food");
    }

    // A converter is only housed beside a job that makes its input
    private static void assertFed(TestContext context, Identifier structure, SettlementRecord record, Registry<JobOutput> outputs, String job) {
        JobOutput output = outputs.get(MiddleEarth.id(job));
        if (output == null || output.uses().isEmpty())
            return;
        boolean fed = record.residents().keySet().stream().map(other -> outputs.get(MiddleEarth.id(other)))
                .anyMatch(other -> other != null && !other.converts() && ConverterInputs.feeds(other, output.uses(), SettlementNeeds.REGISTRY));
        context.assertTrue(fed, structure + " houses a " + job + " with nothing to make its input");
    }

    // Guards come from barracks bed tags, not from staffing, so a count above the stage's want is logged, not failed
    private static void logStart(MinecraftServer server, Identifier structure, int spot, SettlementRecord record) {
        SettlementType type = Settlements.typeOf(server, record);
        SettlementType.Staff guards = type == null ? null : type.staffAt(record.stage()).get("guard");
        LOG.info("{} at {}: stage {}, beds {}, residents {} {}, guards wanted {}, workplaces {}", structure, spot, record.stage(),
                record.beds(), record.residentCount(), new TreeMap<>(record.residents()), guards == null ? 0 : guards.count(),
                new TreeSet<>(record.staff().workplaces()));
    }

    private static int foodMadeUnattended(MinecraftServer server, SettlementRecord record, Registry<JobOutput> outputs) {
        SettlementEconomy economy = SettlementDays.economyOf(record, SettlementRules.DEFAULT);
        int before = SettlementDays.foodCount(economy);
        SettlementDays.Outcome outcome = SettlementDays.runDay(record, Settlements.typeOf(server, record), SettlementRules.DEFAULT,
                job -> outputs.get(MiddleEarth.id(job)), job -> SettlementDays.canWork(server, record, job), false);
        return SettlementDays.foodCount(economy) - before + outcome.eaten();
    }

    private static void loadChunks(ServerWorld world, int x, int z, int radius) {
        for (int cx = (x >> 4) - radius; cx <= (x >> 4) + radius; cx++)
            for (int cz = (z >> 4) - radius; cz <= (z >> 4) + radius; cz++)
                world.getChunk(cx, cz);
    }

    // places the structure as world generation does: its start kept in its chunk and referenced from every chunk it
    // covers, which /place structure leaves out; null when it plans no pieces here
    private static @Nullable StructureStart generate(ServerWorld world, Identifier id, int x, int z) {
        RegistryEntry<Structure> structure = world.getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE).getEntry(id).orElseThrow();
        ChunkGenerator generator = world.getChunkManager().getChunkGenerator();
        ChunkPos chunk = new ChunkPos(x >> 4, z >> 4);
        StructureStart start = structure.value().createStructureStart(structure, world.getRegistryKey(), world.getRegistryManager(), generator,
                generator.getBiomeSource(), world.getChunkManager().getNoiseConfig(), world.getStructureTemplateManager(), world.getSeed(), chunk, 0,
                world, biome -> true);
        if (!start.hasChildren()) return null;
        start.getBoundingBox().streamChunkPos().forEach(in -> {
            start.place(world, world.getStructureAccessor(), generator, world.getRandom(),
                    new BlockBox(in.getStartX(), world.getBottomY(), in.getStartZ(), in.getEndX(), world.getTopYInclusive() + 1, in.getEndZ()), in);
            world.getStructureAccessor().addStructureReference(ChunkSectionPos.from(in, 0), structure.value(), chunk.toLong(), world.getChunk(in.x, in.z));
        });
        world.getStructureAccessor().setStructureStart(ChunkSectionPos.from(chunk, 0), structure.value(), start, world.getChunk(chunk.x, chunk.z));
        return start;
    }

    private static void place(ServerWorld world, Identifier structure, int x, int z) {
        MinecraftServer server = world.getServer();
        server.getCommandManager().parseAndExecute(server.getCommandSource().withWorld(world).withSilent(),
                "place structure " + structure + " " + x + " -60 " + z);
    }
}
