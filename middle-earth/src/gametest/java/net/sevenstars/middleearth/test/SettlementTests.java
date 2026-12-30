package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.nbt.NbtOps;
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
import net.sevenstars.middleearth.features.world.settlement.SettlementProperty;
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
import net.sevenstars.middleearth.features.world.registry.WorldDataValidator;
import net.sevenstars.middleearth.features.world.settlement.SettlementRecord;
import net.sevenstars.middleearth.features.world.settlement.SettlementTicks;
import net.sevenstars.middleearth.features.world.settlement.SettlementType;
import net.sevenstars.middleearth.features.world.settlement.Settlements;
import net.sevenstars.middleearth.features.world.registry.WorldRegistries;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** World Update stage 1a tests: settlement records. */
public class SettlementTests {
    private static final Identifier CAMP = Identifier.of("middle-earth", "gundabad_camp");
    private static final Identifier TOWER = Identifier.of("middle-earth", "gundabad_watch_tower");
    private static final Identifier GUNDABAD = Identifier.of("middle-earth", "hobgoblin_tribes.gundabad");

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
                List.of(), Map.of(), List.of(), Map.of(), List.of(), Map.of());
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
