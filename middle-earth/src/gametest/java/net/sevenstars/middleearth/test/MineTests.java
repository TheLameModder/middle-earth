package net.sevenstars.middleearth.test;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.datafixers.util.Pair;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.JigsawBlock;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.entity.decoration.ArmorStandEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtDouble;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtInt;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtOps;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.entry.RegistryEntryList;
import net.minecraft.resource.Resource;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructurePlacementData;
import net.minecraft.structure.StructureStart;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.structure.StructureTemplateManager;
import net.minecraft.structure.pool.SinglePoolElement;
import net.minecraft.structure.pool.StructurePool;
import net.minecraft.structure.pool.StructurePoolElement;
import net.minecraft.test.TestContext;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.ChunkPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.Box;
import net.minecraft.util.math.Vec3i;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.biome.Biome;
import net.minecraft.world.chunk.ChunkStatus;
import net.minecraft.world.gen.structure.Structure;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.generation.biomes.BiomeKeyRegistryME;
import net.sevenstars.middleearth.features.generation.caves.LongbeardMine;
import net.sevenstars.middleearth.features.generation.caves.MineData;
import net.sevenstars.middleearth.features.generation.caves.MineLayout;
import net.sevenstars.middleearth.features.generation.caves.MistyBridges;
import net.sevenstars.middleearth.features.generation.caves.MistyDwarfMineStructure;
import net.sevenstars.middleearth.features.generation.caves.MistyStart;
import net.sevenstars.middleearth.features.generation.dimension.DimensionRegistryME;
import net.sevenstars.middleearth.features.generation.placement.SitedSpread;
import net.sevenstars.middleearth.features.smithing.rack.SmithingRacks;
import net.sevenstars.middleearth.features.smithing.rack.WeaponRackBlock;
import net.sevenstars.middleearth.features.smithing.rack.WeaponRackBlockEntity;
import net.sevenstars.middleearth.features.world.structure.DoorProfiles;
import net.sevenstars.middleearth.features.world.structure.KnockThrough;
import net.sevenstars.middleearth.features.world.structure.RackFill;
import net.sevenstars.middleearth.features.world.structure.StandFill;
import net.sevenstars.middleearth.features.world.structure.StructureStores;
import net.sevenstars.middleearth.features.world.structure.build.BuildProject;
import net.sevenstars.middleearth.features.world.structure.build.BuildProjects;

import net.sevenstars.middleearth.resources.datas.structure_features.StructureFeatureData;

import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The dwarf mines' numbers come from their structure JSON: each mine reads what it grew by before they moved there,
 * the Misty mine's peaks tag resolves to the nine peak biomes, and the codecs round-trip and refuse broken values.
 * The fortresses' build projects fit the alcoves they grow from; with -Dmiddleearth.buildProjects, planned fortresses
 * near Erebor are read for their anchors, and each alcove placed again at its own anchor lands where the jigsaw put it. */
public class MineTests {
    private static final MineLayout.Shape SHAPE = new MineLayout.Shape(2, 6, 8, 24, 6, 4);
    private static final MineLayout MISTY = new MineLayout(new MineLayout.Waves(30, 3, 8, 9, 12, 9, 3, 32), SHAPE,
            new MineLayout.Salts(5000, 6100, 6200, 6300, 6400, 7000, 100, 9000, 9500, 9600));
    private static final MineLayout LONGBEARD = new MineLayout(new MineLayout.Waves(30, 3, 6, 7, 8, 9, 2, 32), SHAPE,
            new MineLayout.Salts(7100, 7200, 7300, 7400, 7500, 7600, 100, 8000, 8500, 8600));
    private static final LongbeardMine.Hub HUB = new LongbeardMine.Hub(10, 3, 4, 4, 18, 2, 16, 2, 7700);
    private static final MistyStart MISTY_START = new MistyStart(0.8f, 256, 160, 64, 3, 1, 5, 0.2f, 2, 2, 20, 200, 400, 4100);
    private static final MistyBridges MISTY_BRIDGES = new MistyBridges(4, 2, 4, 2, 24, 7, 23, 4, 0.6f, 1, 5, 4243, 5000);
    private static final String PEAKS = "#middle-earth:has_structure/misty_mine_peaks";
    private static final Set<RegistryKey<Biome>> PEAK_BIOMES = Set.of(
            BiomeKeyRegistryME.CARADHRAS_BASE, BiomeKeyRegistryME.CARADHRAS, BiomeKeyRegistryME.CARADHRAS_PEAKS,
            BiomeKeyRegistryME.CELEBDIL_BASE, BiomeKeyRegistryME.CELEBDIL, BiomeKeyRegistryME.CELEBDIL_PEAKS,
            BiomeKeyRegistryME.FANUIDHOL_BASE, BiomeKeyRegistryME.FANUIDHOL, BiomeKeyRegistryME.FANUIDHOL_PEAKS);
    private static final boolean BUILD_PROJECTS = Boolean.getBoolean("middleearth.buildProjects");
    // reloading the server's data disturbs tests running beside it, so the reload check runs only when asked
    private static final boolean STORES_RELOAD = Boolean.getBoolean("middleearth.storesReload");
    private static final Identifier STORES_ROOM = MiddleEarth.id("test/stores_room");
    private static final BlockPos CHEST = new BlockPos(1, 0, 1), BARREL = new BlockPos(3, 0, 1), TABLE = new BlockPos(2, 0, 2);
    private static final int RELOAD_POLL_TICKS = 5, RELOAD_POLLS = 200;
    private static final Identifier RACK_TABLE = MiddleEarth.id("test/rack"), WORN_RACK_TABLE = MiddleEarth.id("test/rack_worn");
    private static final int RACK_POSITIONS = 200;
    private static final List<String> DOORWAY_PROFILES = List.of("h6", "h4", "h2");
    private static final Identifier NO_COPIES_PROJECT = MiddleEarth.id("test/no_doorway_copies");
    private static final Set<String> ROOM_NAMES = Set.of("middle-earth:longbeards/rooms", "middle-earth:longbeards/hall_room");
    // copies whose doorway was rebuilt for a smaller doorway: they may differ from their source in the doorway wall only
    private static final Set<Identifier> RESHAPED = Stream.of("alcove_shrine", "alcove_stores", "alcove_tools", "great_forge", "great_hall")
            .flatMap(room -> Stream.of("_h4", "_h2").map(profile -> MiddleEarth.id("longbeards/rooms/" + room + profile)))
            .collect(Collectors.toUnmodifiableSet());
    // the pools rooms are drawn from; passages still link to each other by the name rooms, through their own pools
    private static final Set<Identifier> ROOM_POOLS = Set.of("hall_room", "hall_lower_room", "deep_room", "deep_top_room", "deep_lower_room",
            "hold_room", "hold_top_room", "hold_lower_room", "rooms_fallback", "hall_room_fallback").stream()
            .map(pool -> MiddleEarth.id("longbeards/" + pool)).collect(Collectors.toUnmodifiableSet());
    private static final Set<Identifier> FALLBACKS = Set.of(MiddleEarth.id("longbeards/rooms/fallback"), MiddleEarth.id("longbeards/hall_room_fallback"));
    private static final Identifier STAND_TABLE = MiddleEarth.id("test/stand");
    private static final int STAND_PLACEMENTS = 40, STAND_ROW = 6;
    private static final List<EquipmentSlot> ARMOUR = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    private static final BlockPos NEAR_EREBOR = new BlockPos(SitedSpread.scaled(67296 + 1900), 100, SitedSpread.scaled(22656 + 1500));
    private static final int LOCATE_RADIUS = 40, LOCATE_BIOME_BLOCKS = 12800, LOCATE_BIOME_STEP = 64, SPREAD = 1200, SITES = 3;
    private static final List<String> FORTRESSES = List.of("longbeards_hall", "longbeards_hold", "longbeards_deep");
    private static final Map<String, LongbeardMine.Tier> TIERS = Map.of(
            "longbeards_hall", new LongbeardMine.Tier(20, 30, 1, 40, LONGBEARD, HUB),
            "longbeards_hold", new LongbeardMine.Tier(60, 100, 2, 64, LONGBEARD, HUB),
            "longbeards_deep", new LongbeardMine.Tier(150, 250, 3, 100, LONGBEARD, HUB));

    @GameTest
    public void fortressMinesReadTheirOldNumbers(TestContext context) {
        TIERS.forEach((name, expected) -> {
            LongbeardMine.Tier tier = MineData.tier(MiddleEarth.id(name));
            context.assertTrue(expected.equals(tier), name + " reads " + tier + ", not " + expected);
        });
        context.assertTrue(MineData.tier(MiddleEarth.id("misty_dwarf_mine")) == null, "the Misty mine is no fortress mine");
        context.complete();
    }

    @GameTest
    public void mistyMineReadsItsOldNumbers(TestContext context) {
        JsonObject json = structureJson(context, "misty_dwarf_mine");
        DataResult<MineLayout> layout = MineLayout.CODEC.parse(JsonOps.INSTANCE, json.get("layout"));
        context.assertTrue(layout.result().equals(Optional.of(MISTY)), "misty_dwarf_mine reads " + layout);
        DataResult<MistyStart> start = MistyStart.CODEC.parse(JsonOps.INSTANCE, json.get("start"));
        context.assertTrue(start.result().equals(Optional.of(MISTY_START)), "misty_dwarf_mine's start reads " + start);
        DataResult<MistyBridges> bridges = MistyBridges.CODEC.parse(JsonOps.INSTANCE, json.get("bridges"));
        context.assertTrue(bridges.result().equals(Optional.of(MISTY_BRIDGES)), "misty_dwarf_mine's bridges read " + bridges);
        context.assertTrue(PEAKS.equals(json.get("peaks").getAsString()), "misty_dwarf_mine's peaks are " + json.get("peaks"));
        context.complete();
    }

    @GameTest
    public void mistyPeaksAreTheNinePeakBiomes(TestContext context) {
        Structure structure = context.getWorld().getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE).get(MiddleEarth.id("misty_dwarf_mine"));
        context.assertTrue(structure instanceof MistyDwarfMineStructure, "misty_dwarf_mine is " + structure);
        Set<RegistryKey<Biome>> peaks = ((MistyDwarfMineStructure) structure).peakBiomes(context.getWorld().getRegistryManager());
        context.assertTrue(PEAK_BIOMES.equals(peaks), "the Misty mine's peaks resolve to " + peaks);
        context.complete();
    }

    @GameTest
    public void mistyRulesRefuseBrokenValues(TestContext context) {
        JsonObject start = MistyStart.CODEC.encodeStart(JsonOps.INSTANCE, MISTY_START).getOrThrow().getAsJsonObject();
        refusedBy(context, MistyStart.CODEC, start, "target_max", 100);
        refusedBy(context, MistyStart.CODEC, start, "peaks_chance", 300);
        refusedBy(context, MistyStart.CODEC, start, "delved_deep", 4);
        JsonObject bridges = MistyBridges.CODEC.encodeStart(JsonOps.INSTANCE, MISTY_BRIDGES).getOrThrow().getAsJsonObject();
        refusedBy(context, MistyBridges.CODEC, bridges, "max_gap", 7);
        JsonObject tier = LongbeardMine.Tier.CODEC.encodeStart(JsonOps.INSTANCE, TIERS.get("longbeards_hall")).getOrThrow().getAsJsonObject();
        tier.getAsJsonObject("hub").remove("lead");
        context.assertTrue(LongbeardMine.Tier.CODEC.parse(JsonOps.INSTANCE, tier).error().isPresent(), "a tier without hub.lead decodes");
        context.complete();
    }

    private static <T> void refusedBy(TestContext context, Codec<T> codec, JsonObject good, String key, int value) {
        JsonObject broken = good.deepCopy();
        broken.addProperty(key, value);
        context.assertTrue(codec.parse(JsonOps.INSTANCE, broken).error().isPresent(), "a value of " + key + " " + value + " decodes");
    }

    @GameTest
    public void layoutRoundTripsAndRefusesBrokenValues(TestContext context) {
        for (MineLayout layout : new MineLayout[]{MISTY, LONGBEARD}) {
            JsonElement encoded = MineLayout.CODEC.encodeStart(JsonOps.INSTANCE, layout).getOrThrow();
            context.assertTrue(MineLayout.CODEC.parse(JsonOps.INSTANCE, encoded).result().equals(Optional.of(layout)), "layout doesn't round-trip: " + encoded);
        }
        JsonObject good = MineLayout.CODEC.encodeStart(JsonOps.INSTANCE, MISTY).getOrThrow().getAsJsonObject();
        refused(context, good, "waves", "jitter", 24);
        refused(context, good, "waves", "size_spread", 0);
        refused(context, good, "shape", "rock_cells", 10);
        JsonObject missing = good.deepCopy();
        missing.getAsJsonObject("salts").remove("cap_plug");
        context.assertTrue(MineLayout.CODEC.parse(JsonOps.INSTANCE, missing).error().isPresent(), "a layout without salts.cap_plug decodes");
        JsonObject tier = LongbeardMine.Tier.CODEC.encodeStart(JsonOps.INSTANCE, TIERS.get("longbeards_hall")).getOrThrow().getAsJsonObject();
        tier.addProperty("max_pieces", 10);
        context.assertTrue(LongbeardMine.Tier.CODEC.parse(JsonOps.INSTANCE, tier).error().isPresent(), "a tier with max_pieces below min_pieces decodes");
        context.complete();
    }

    private static void refused(TestContext context, JsonObject good, String group, String key, int value) {
        JsonObject broken = good.deepCopy();
        broken.getAsJsonObject(group).addProperty(key, value);
        context.assertTrue(MineLayout.CODEC.parse(JsonOps.INSTANCE, broken).error().isPresent(), "a layout with " + group + "." + key + " " + value + " decodes");
    }

    private static JsonObject structureJson(TestContext context, String name) {
        Identifier id = MiddleEarth.id("worldgen/structure/" + name + ".json");
        Optional<Resource> resource = context.getWorld().getServer().getResourceManager().getResource(id);
        context.assertTrue(resource.isPresent(), "no " + id);
        try (Reader reader = resource.get().getReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException exception) {
            throw new IllegalStateException("Couldn't read " + id, exception);
        }
    }
    @GameTest
    public void buildProjectsFitTheirAlcoves(TestContext context) {
        StructureTemplateManager manager = context.getWorld().getServer().getStructureTemplateManager();
        Map<Identifier, BuildProject> projects = BuildProjects.all();
        context.assertTrue(!projects.isEmpty(), "no build projects loaded");
        for (Map.Entry<Identifier, BuildProject> entry : projects.entrySet()) {
            if (entry.getKey().equals(NO_COPIES_PROJECT)) continue;
            BuildProject project = entry.getValue();
            context.assertTrue(manager.getTemplate(project.template()).isPresent(), entry.getKey() + " has no template " + project.template());
            context.assertTrue(!project.replaces().isEmpty(), entry.getKey() + " replaces no alcove");
            for (Identifier alcove : project.replaces()) {
                BuildProjects.Anchor anchor = ownAnchor(context, manager, alcove);
                context.assertTrue(BuildProjects.placement(entry.getKey(), manager, anchor) != null,
                        entry.getKey() + " has no jigsaw named " + anchor.name() + " facing " + anchor.facing() + " to grow from " + alcove);
                fitsEveryDoorwayCopy(context, manager, entry.getKey(), alcove);
            }
        }
        context.complete();
    }

    // each doorway copy of the alcove takes the project's copy for that doorway, at the copy's own anchor
    private static void fitsEveryDoorwayCopy(TestContext context, StructureTemplateManager manager, Identifier project, Identifier alcove) {
        int copies = 0;
        for (String profile : DOORWAY_PROFILES) {
            Identifier copy = Identifier.of(alcove.getNamespace(), alcove.getPath() + "_" + profile);
            if (manager.getTemplate(copy).isEmpty()) continue;
            copies++;
            BuildProjects.Anchor anchor = ownAnchor(context, manager, copy);
            BuildProjects.Placement placement = BuildProjects.placement(project, manager, anchor);
            Identifier wanted = DoorProfiles.variant(BuildProjects.all().get(project).template(), anchor.name());
            context.assertTrue(placement != null && placement.templateId().equals(wanted),
                    project + " grows from " + copy + " as " + (placement == null ? "nothing" : placement.templateId()) + ", not " + wanted);
        }
        context.assertTrue(copies > 0, alcove + " has no doorway copies");
    }

    @GameTest
    public void theWallCapsDoorwayCopiesAreCapsToo(TestContext context) {
        Identifier cap = MiddleEarth.id("longbeards/rooms/fallback");
        context.assertTrue(KnockThrough.isCap(cap), cap + " isn't a cap");
        for (String profile : DOORWAY_PROFILES) {
            Identifier copy = Identifier.of(cap.getNamespace(), cap.getPath() + "_" + profile);
            context.assertTrue(KnockThrough.isCap(copy), copy + " isn't a cap");
        }
        context.assertTrue(!KnockThrough.isCap(MiddleEarth.id("longbeards/rooms/brewery_h6")), "a room copy counts as a cap");
        context.complete();
    }

    @GameTest
    public void aProjectWithNoCopyForTheDoorwayIsRefused(TestContext context) {
        StructureTemplateManager manager = context.getWorld().getServer().getStructureTemplateManager();
        context.assertTrue(BuildProjects.all().containsKey(NO_COPIES_PROJECT), "the test project isn't loaded");
        Identifier alcove = MiddleEarth.id("longbeards/rooms/alcove_stores_h6");
        BuildProjects.Anchor anchor = ownAnchor(context, manager, alcove);
        context.assertTrue(BuildProjects.placement(NO_COPIES_PROJECT, manager, anchor) == null, "a project with no copy for " + anchor.name() + " was placed");
        context.complete();
    }

    @GameTest
    public void roomCopiesAreTheirSourcesButForTheRoomJigsawName(TestContext context) {
        StructureTemplateManager manager = context.getWorld().getServer().getStructureTemplateManager();
        List<Identifier> copies = manager.streamTemplates().filter(id -> id.getNamespace().equals(MiddleEarth.MOD_ID)
                && id.getPath().startsWith("longbeards/") && DoorProfiles.profile(id).isPresent()).toList();
        context.assertTrue(!copies.isEmpty(), "no doorway copies");
        for (Identifier copy : copies) {
            Identifier source = DoorProfiles.base(copy);
            context.assertTrue(manager.getTemplate(source).isPresent(), copy + " has no source " + source);
            NbtCompound saved = manager.getTemplate(source).orElseThrow().writeNbt(new NbtCompound());
            NbtCompound copied = withoutRoomNames(manager.getTemplate(copy).orElseThrow().writeNbt(new NbtCompound()));
            NbtCompound original = withoutRoomNames(saved);
            if (RESHAPED.contains(copy)) {
                int wall = doorwayWall(saved);
                context.assertTrue(wall >= 0, source + " has no room jigsaw");
                context.assertTrue(sameOffTheDoorwayWall(copied, original, wall), copy + " differs from " + source + " off its doorway wall");
            } else {
                context.assertTrue(copied.equals(original), copy + " differs from " + source + " beyond its room jigsaw's name");
            }
        }
        context.complete();
    }

    // the x of the room jigsaw, whose column is the room's doorway wall; -1 when there is none
    private static int doorwayWall(NbtCompound saved) {
        for (NbtElement block : saved.getListOrEmpty("blocks")) {
            if (!(block instanceof NbtCompound compound)) continue;
            Identifier id = Identifier.tryParse(compound.getCompoundOrEmpty("nbt").getString("name", ""));
            if (id != null && ROOM_NAMES.contains(DoorProfiles.base(id).toString())) return compound.getListOrEmpty("pos").getInt(0, -1);
        }
        return -1;
    }

    // the size, the entities and every block off the doorway wall, each block read through its own palette
    private static boolean sameOffTheDoorwayWall(NbtCompound copy, NbtCompound source, int wall) {
        return Objects.equals(copy.get("size"), source.get("size")) && Objects.equals(copy.get("entities"), source.get("entities"))
                && blocksOffTheWall(copy, wall).equals(blocksOffTheWall(source, wall));
    }

    private static Map<NbtElement, List<NbtElement>> blocksOffTheWall(NbtCompound template, int wall) {
        NbtList palette = template.getListOrEmpty("palette");
        Map<NbtElement, List<NbtElement>> blocks = new HashMap<>();
        for (NbtElement element : template.getListOrEmpty("blocks")) {
            if (!(element instanceof NbtCompound block)) continue;
            NbtList pos = block.getListOrEmpty("pos");
            if (pos.getInt(0, wall) != wall) blocks.put(pos, Arrays.asList(palette.getCompoundOrEmpty(block.getInt("state", 0)), block.get("nbt")));
        }
        return blocks;
    }

    // a copy of the saved template with every room jigsaw's name blanked; writeNbt shares each block's nbt with the
    // cached template, so editing it in place would rename the doorways for every later test
    private static NbtCompound withoutRoomNames(NbtCompound saved) {
        NbtCompound template = saved.copy();
        for (NbtElement block : template.getListOrEmpty("blocks")) {
            if (!(block instanceof NbtCompound compound)) continue;
            NbtCompound nbt = compound.getCompoundOrEmpty("nbt");
            String name = nbt.getString("name", "");
            Identifier id = Identifier.tryParse(name);
            if (id != null && ROOM_NAMES.contains(DoorProfiles.base(id).toString())) nbt.remove("name");
        }
        return template;
    }

    @GameTest
    public void longbeardRoomDoorwaysUseOnlyTheProfileNames(TestContext context) {
        StructureTemplateManager manager = context.getWorld().getServer().getStructureTemplateManager();
        Registry<StructurePool> pools = context.getWorld().getRegistryManager().getOrThrow(RegistryKeys.TEMPLATE_POOL);
        for (Map.Entry<RegistryKey<StructurePool>, StructurePool> pool : pools.getEntrySet()) {
            Identifier id = pool.getKey().getValue();
            if (!id.getNamespace().equals(MiddleEarth.MOD_ID) || !id.getPath().startsWith("longbeards/")) continue;
            for (StructurePoolElement element : pool.getValue().getElementIndicesInRandomOrder(Random.create(0)).stream().distinct().toList()) {
                if (!(element instanceof SinglePoolElement single) || single.location.left().isEmpty()) continue;
                Identifier template = single.location.left().get();
                for (StructureTemplate.StructureBlockInfo jigsaw : manager.getTemplateOrBlank(template).getInfosForBlock(BlockPos.ORIGIN, new StructurePlacementData(), Blocks.JIGSAW)) {
                    if (jigsaw.nbt() == null) continue;
                    String name = jigsaw.nbt().getString("name", ""), target = jigsaw.nbt().getString("target", "");
                    Identifier joins = Identifier.tryParse(jigsaw.nbt().getString("pool", ""));
                    context.assertTrue(!ROOM_POOLS.contains(id) || !ROOM_NAMES.contains(name), template + " in " + id + " still answers to " + name);
                    context.assertTrue(joins == null || !ROOM_POOLS.contains(joins) || !ROOM_NAMES.contains(target), template + " in " + id + " still asks " + joins + " for " + target);
                }
                if (FALLBACKS.contains(DoorProfiles.base(template)))
                    context.assertTrue(id.getPath().endsWith("_fallback"), template + " is a weighted element of " + id);
            }
        }
        context.complete();
    }

    private static void placesBottomUp(TestContext context, Identifier project, List<StructureTemplate.StructureBlockInfo> blocks) {
        context.assertTrue(!blocks.isEmpty(), project + " places no blocks");
        for (int i = 1; i < blocks.size(); i++) {
            context.assertTrue(blocks.get(i - 1).pos().getY() <= blocks.get(i).pos().getY(), project + " places " + blocks.get(i).pos() + " before the layer under it");
            context.assertTrue(!blocks.get(i).state().isOf(Blocks.JIGSAW) && !blocks.get(i).state().isAir(), project + " places a jigsaw or air at " + blocks.get(i).pos());
        }
    }

    // the alcove as placed unturned at the origin, anchored by its one sideways jigsaw
    private static BuildProjects.Anchor ownAnchor(TestContext context, StructureTemplateManager manager, Identifier alcove) {
        StructureTemplate template = manager.getTemplateOrBlank(alcove);
        StructurePlacementData unturned = new StructurePlacementData();
        for (StructureTemplate.StructureBlockInfo jigsaw : template.getInfosForBlock(BlockPos.ORIGIN, unturned, Blocks.JIGSAW)) {
            Direction facing = JigsawBlock.getFacing(jigsaw.state());
            if (facing.getAxis().isVertical() || jigsaw.nbt() == null) continue;
            Identifier name = Identifier.of(jigsaw.nbt().getString("name", "minecraft:empty"));
            return new BuildProjects.Anchor(jigsaw.pos(), facing, name, alcove, BlockPos.ORIGIN, template.calculateBoundingBox(unturned, BlockPos.ORIGIN));
        }
        throw new IllegalStateException(alcove + " has no sideways jigsaw");
    }

    @GameTest(maxTicks = 400_000)
    public void plannedFortressesOfferAnchorsWhereTheJigsawPutTheAlcove(TestContext context) {
        if (!BUILD_PROJECTS) {
            context.complete();
            return;
        }
        ServerWorld me = context.getWorld().getServer().getWorld(DimensionRegistryME.ME_WORLD_KEY);
        context.assertTrue(me != null, "no Middle-earth world");
        StructureTemplateManager manager = me.getServer().getStructureTemplateManager();
        Set<Identifier> alcoves = new HashSet<>();
        for (BuildProject project : BuildProjects.all().values()) alcoves.addAll(project.replaces());
        Pair<BlockPos, RegistryEntry<Biome>> home = me.locateBiome(biome -> biome.matchesId(MiddleEarth.id("lonely_mountain_taiga")),
                NEAR_EREBOR, LOCATE_BIOME_BLOCKS, LOCATE_BIOME_STEP, LOCATE_BIOME_STEP);
        context.assertTrue(home != null, "no lonely_mountain_taiga near Erebor");
        for (String name : FORTRESSES) {
            int anchors = 0;
            for (StructureStart start : starts(me, name, home.getFirst())) {
                for (BuildProjects.Option option : BuildProjects.forStart(start, MiddleEarth.id(name), manager)) {
                    anchors++;
                    alcoveLandsAgain(context, manager, option.anchor());
                    for (Identifier project : option.projects()) {
                        BuildProjects.Placement placement = BuildProjects.placement(project, manager, option.anchor());
                        context.assertTrue(clear(start, option.anchor(), placement.box()), name + " offers " + project + " at " + option.anchor().jigsaw() + " where it overlaps another piece");
                        placesBottomUp(context, project, BuildProjects.blocks(placement, start, me));
                    }
                }
            }
            context.assertTrue(anchors > 0, "no " + name + " near Erebor has an alcove to build from");
        }
        context.complete();
    }

    private static void alcoveLandsAgain(TestContext context, StructureTemplateManager manager, BuildProjects.Anchor anchor) {
        BuildProjects.Placement again = BuildProjects.placement(anchor.alcove(), anchor.alcove(), BuildProject.NO_PROCESSORS, manager, anchor);
        context.assertTrue(again != null, anchor.alcove() + " at " + anchor.jigsaw() + " can't be placed at its own anchor");
        context.assertTrue(again.box().equals(anchor.alcoveBox()), anchor.alcove() + " placed again stands at " + again.box() + ", the jigsaw put it at " + anchor.alcoveBox());
    }

    private static boolean clear(StructureStart start, BuildProjects.Anchor anchor, BlockBox box) {
        for (StructurePiece piece : start.getChildren()) if (!piece.getBoundingBox().equals(anchor.alcoveBox()) && piece.getBoundingBox().intersects(box)) return false;
        return true;
    }

    private static List<StructureStart> starts(ServerWorld me, String name, BlockPos origin) {
        RegistryEntry<Structure> structure = me.getRegistryManager().getOrThrow(RegistryKeys.STRUCTURE).getEntry(MiddleEarth.id(name)).orElseThrow();
        Set<ChunkPos> seen = new HashSet<>();
        List<StructureStart> starts = new ArrayList<>();
        for (BlockPos probe : List.of(origin, origin.add(SPREAD, 0, 0), origin.add(-SPREAD, 0, 0), origin.add(0, 0, SPREAD), origin.add(0, 0, -SPREAD))) {
            Pair<BlockPos, RegistryEntry<Structure>> found = me.getChunkManager().getChunkGenerator().locateStructure(me, RegistryEntryList.of(structure), probe, LOCATE_RADIUS, false);
            if (found == null) continue;
            ChunkPos chunk = new ChunkPos(found.getFirst());
            if (!seen.add(chunk)) continue;
            StructureStart start = me.getChunk(chunk.x, chunk.z, ChunkStatus.STRUCTURE_STARTS, true).getStructureStart(structure.value());
            if (start != null && start.hasChildren()) starts.add(start);
            if (starts.size() == SITES) break;
        }
        return starts;
    }
    @GameTest
    public void storeOverlaysLandOnTheirContainersWhenTheRoomIsTurned(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos corner = context.getAbsolutePos(new BlockPos(0, 1, 0));
        world.setBlockState(corner.add(CHEST), Blocks.CHEST.getDefaultState());
        world.setBlockState(corner.add(BARREL), Blocks.BARREL.getDefaultState());
        world.setBlockState(corner.add(TABLE), Blocks.CRAFTING_TABLE.getDefaultState());
        StructureTemplate room = new StructureTemplate();
        room.saveFromWorld(world, corner, new Vec3i(4, 1, 4), false, List.of());
        List<StructureStores.Entry> entries = List.of(
                new StructureStores.Entry(CHEST, Optional.of(StructureFeatureData.Store.Kind.WORKSHOP), List.of(), Optional.of(TABLE), false),
                new StructureStores.Entry(BARREL, Optional.of(StructureFeatureData.Store.Kind.WAREHOUSE), List.of(), Optional.empty(), false),
                new StructureStores.Entry(new BlockPos(0, 0, 3), Optional.of(StructureFeatureData.Store.Kind.SLOT), List.of(), Optional.empty(), false));
        // each turn placed where it stays inside the 4 by 4 corner: a quarter turn from x 3, a half turn from x and z 3
        Map<BlockRotation, BlockPos> turns = Map.of(BlockRotation.CLOCKWISE_90, new BlockPos(3, 0, 0), BlockRotation.CLOCKWISE_180, new BlockPos(3, 0, 3));
        for (Map.Entry<BlockRotation, BlockPos> turn : turns.entrySet()) {
            clear(world, corner);
            BlockPos origin = corner.add(turn.getValue());
            StructurePlacementData placement = new StructurePlacementData().setRotation(turn.getKey());
            room.place(world, origin, origin, placement, world.getRandom(), Block.NOTIFY_LISTENERS);
            UnaryOperator<BlockPos> toWorld = pos -> StructureTemplate.transform(placement, pos).add(origin);
            List<StructureFeatureData.Store> inferred = List.of(
                    new StructureFeatureData.Store(toWorld.apply(CHEST), StructureFeatureData.Store.Kind.STOCKROOM, List.of(), Optional.empty()),
                    new StructureFeatureData.Store(toWorld.apply(BARREL), StructureFeatureData.Store.Kind.STOCKROOM, List.of(), Optional.empty()));
            List<String> skipped = new ArrayList<>();
            List<StructureFeatureData.Store> merged = StructureStores.merge(STORES_ROOM, entries, toWorld, inferred, skipped::add);
            context.assertTrue(merged.size() == 3 && skipped.isEmpty(), turn.getKey() + ": merged " + merged + ", skipped " + skipped);
            for (StructureFeatureData.Store store : merged) {
                BlockState there = world.getBlockState(store.pos());
                if (store.kind().holdsGoods()) context.assertTrue(there.isOf(Blocks.CHEST) || there.isOf(Blocks.BARREL), turn.getKey() + ": the " + store.kind() + " at " + store.pos() + " is on " + there);
                else context.assertTrue(there.isAir(), turn.getKey() + ": the slot at " + store.pos() + " is on " + there);
                store.station().ifPresent(station -> context.assertTrue(world.getBlockState(station).isOf(Blocks.CRAFTING_TABLE),
                        turn.getKey() + ": the station at " + station + " is on " + world.getBlockState(station)));
            }
        }
        context.complete();
    }

    private static void clear(ServerWorld world, BlockPos corner) {
        for (BlockPos pos : BlockPos.iterate(corner, corner.add(3, 0, 3))) world.setBlockState(pos, Blocks.AIR.getDefaultState());
    }

    @GameTest
    public void theTestStoreOverlayIsLoaded(TestContext context) {
        List<StructureFeatureData.Store> merged = StructureStores.merge(STORES_ROOM, UnaryOperator.identity(),
                List.of(new StructureFeatureData.Store(CHEST, StructureFeatureData.Store.Kind.STOCKROOM, List.of(), Optional.empty())));
        context.assertTrue(merged.size() == 2, "the test overlay gives " + merged);
        context.assertTrue(merged.stream().anyMatch(store -> store.pos().equals(CHEST) && store.kind() == StructureFeatureData.Store.Kind.WORKSHOP
                && store.station().equals(Optional.of(TABLE))), "the overlay didn't replace the chest's guess: " + merged);
        context.complete();
    }

    @GameTest
    public void aDoorwayCopyTakesItsSourcesStoreOverlay(TestContext context) {
        List<StructureFeatureData.Store> inferred = List.of(new StructureFeatureData.Store(CHEST, StructureFeatureData.Store.Kind.STOCKROOM, List.of(), Optional.empty()));
        List<StructureFeatureData.Store> source = StructureStores.merge(STORES_ROOM, UnaryOperator.identity(), inferred);
        for (String profile : DOORWAY_PROFILES) {
            Identifier copy = Identifier.of(STORES_ROOM.getNamespace(), STORES_ROOM.getPath() + "_" + profile);
            List<StructureFeatureData.Store> merged = StructureStores.merge(copy, UnaryOperator.identity(), inferred);
            context.assertTrue(merged.equals(source), copy + " gives " + merged + ", its source " + source);
        }
        context.complete();
    }

    @GameTest(maxTicks = RELOAD_POLL_TICKS * RELOAD_POLLS + 20)
    public void aReloadRunsTheStoreListenersAndKeepsTheOverlay(TestContext context) {
        if (!STORES_RELOAD) {
            context.complete();
            return;
        }
        AtomicInteger heard = new AtomicInteger();
        StructureStores.onReload(heard::incrementAndGet);
        MinecraftServer server = context.getWorld().getServer();
        CompletableFuture<Void> reload = server.reloadResources(server.getDataPackManager().getEnabledIds());
        awaitReload(context, reload, RELOAD_POLLS, () -> {
            context.assertTrue(heard.get() == 1, "the store listener ran " + heard.get() + " times on one reload");
            context.assertTrue(StructureStores.merge(STORES_ROOM, UnaryOperator.identity(), List.of()).size() == 1, "the slot of the test overlay is gone after the reload");
            context.complete();
        });
    }

    private static void awaitReload(TestContext context, CompletableFuture<Void> reload, int polls, Runnable then) {
        context.assertTrue(polls > 0, "the reload didn't finish");
        if (reload.isDone()) then.run();
        else context.waitAndRun(RELOAD_POLL_TICKS, () -> awaitReload(context, reload, polls - 1, then));
    }
    private static StructureTemplate.StructureBlockInfo markedRack(BlockPos pos, Identifier table) {
        NbtCompound nbt = new NbtCompound();
        nbt.putString(RackFill.FILL, table.toString());
        return new StructureTemplate.StructureBlockInfo(pos, SmithingRacks.WEAPON_RACK_DOUBLE.getDefaultState(), nbt);
    }

    private static List<ItemStack> weapons(ServerWorld world, NbtCompound nbt) {
        List<ItemStack> weapons = new ArrayList<>();
        for (String key : nbt.getKeys())
            if (key.startsWith("weapon")) weapons.add(ItemStack.CODEC.parse(world.getRegistryManager().getOps(NbtOps.INSTANCE), nbt.get(key)).getOrThrow());
        return weapons;
    }

    private static NbtCompound filled(ServerWorld world, StructureTemplate.StructureBlockInfo rack) {
        return RackFill.INSTANCE.process(world, rack.pos(), rack.pos(), rack, rack, new StructurePlacementData()).nbt();
    }

    @GameTest
    public void racksFillBySeedAndPositionWithSomeSlotsEmptyAndOnlyWeapons(TestContext context) {
        ServerWorld world = context.getWorld();
        int slots = ((WeaponRackBlock) SmithingRacks.WEAPON_RACK_DOUBLE).slots().length;
        boolean partial = false;
        for (int i = 0; i < RACK_POSITIONS; i++) {
            StructureTemplate.StructureBlockInfo rack = markedRack(new BlockPos(i * 7, 64, -i * 3), RACK_TABLE);
            NbtCompound first = filled(world, rack);
            context.assertTrue(first.equals(filled(world, rack)), "the rack at " + rack.pos() + " filled differently twice");
            context.assertTrue(!first.contains(RackFill.FILL), "the fill mark stayed on the rack at " + rack.pos());
            List<ItemStack> weapons = weapons(world, first);
            context.assertTrue(weapons.size() <= slots, "the rack at " + rack.pos() + " holds " + weapons.size() + " in " + slots + " slots");
            for (ItemStack weapon : weapons) context.assertTrue(WeaponRackBlockEntity.fits(weapon) && weapon.getDamage() == 0, "the rack at " + rack.pos() + " holds " + weapon);
            partial |= weapons.size() < slots;
        }
        context.assertTrue(partial, "every rack was full");
        context.complete();
    }

    @GameTest
    public void wornRacksAreDamagedButNeverBroken(TestContext context) {
        ServerWorld world = context.getWorld();
        for (int i = 0; i < RACK_POSITIONS; i++) {
            List<ItemStack> weapons = weapons(world, filled(world, markedRack(new BlockPos(i, 70, i * 5), WORN_RACK_TABLE)));
            context.assertTrue(!weapons.isEmpty(), "a worn rack at " + i + " is empty");
            for (ItemStack weapon : weapons)
                context.assertTrue(weapon.getDamage() >= weapon.getMaxDamage() / 2 - 1 && weapon.getDamage() < weapon.getMaxDamage(), "worn weapon " + weapon + " has damage " + weapon.getDamage());
        }
        context.complete();
    }

    @GameTest
    public void aRepairPutsBackRacksAndContainersEmpty(TestContext context) {
        ServerWorld world = context.getWorld();
        NbtCompound rack = filled(world, markedRack(BlockPos.ORIGIN, WORN_RACK_TABLE));
        NbtCompound chest = new NbtCompound();
        chest.putString("LootTable", "minecraft:chests/simple_dungeon");
        chest.putLong("LootTableSeed", 1L);
        chest.put("Items", new NbtList());
        chest.putString("CustomName", "\"kept\"");
        chest.putString("weaponX", "kept");
        chest.putString("weapon0", "kept");
        List<StructureTemplate.StructureBlockInfo> repaired = BuildProjects.emptied(List.of(
                new StructureTemplate.StructureBlockInfo(BlockPos.ORIGIN, SmithingRacks.WEAPON_RACK_DOUBLE.getDefaultState(), rack),
                new StructureTemplate.StructureBlockInfo(BlockPos.ORIGIN.up(), Blocks.CHEST.getDefaultState(), chest)));
        context.assertTrue(rack.getKeys().stream().anyMatch(key -> key.startsWith("weapon")), "the first build left the worn rack empty");
        context.assertTrue(repaired.getFirst().nbt().getKeys().stream().noneMatch(key -> key.startsWith("weapon") || key.equals(RackFill.FILL)), "a repaired rack keeps " + repaired.getFirst().nbt());
        NbtCompound putBack = repaired.get(1).nbt();
        context.assertTrue(!putBack.contains("LootTable") && !putBack.contains("LootTableSeed") && !putBack.contains("Items"), "a repaired chest keeps " + putBack);
        context.assertTrue(putBack.contains("CustomName") && putBack.contains("weaponX") && putBack.contains("weapon0"), "a repair dropped more than the chest's contents: " + putBack);
        context.complete();
    }

    @GameTest
    public void everyPoolThatPlacesAMarkedRackRunsTheRackFill(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        StructureTemplateManager manager = server.getStructureTemplateManager();
        List<String> missing = new ArrayList<>();
        for (Map.Entry<Identifier, Resource> pool : server.getResourceManager().findResources("worldgen/template_pool", id -> id.getPath().endsWith(".json")).entrySet()) {
            JsonObject json = readJson(pool.getValue());
            if (json == null || !json.has("elements")) continue;
            for (JsonElement weighted : json.getAsJsonArray("elements")) {
                JsonObject element = weighted.getAsJsonObject().getAsJsonObject("element");
                if (element == null || !element.has("location") || !hasMarkedRack(manager, Identifier.of(element.get("location").getAsString()))) continue;
                if (!runsRackFill(server, element.get("processors"))) missing.add(pool.getKey() + " places " + element.get("location").getAsString());
            }
        }
        context.assertTrue(missing.isEmpty(), "pools place fill-marked racks without middle-earth:rack_fill: " + missing);
        context.complete();
    }

    private static boolean hasMarkedRack(StructureTemplateManager manager, Identifier location) {
        StructureTemplate template = manager.getTemplate(location).orElse(null);
        if (template == null) return false;
        for (Block rack : List.of(SmithingRacks.WEAPON_RACK, SmithingRacks.WEAPON_RACK_DOUBLE))
            for (StructureTemplate.StructureBlockInfo info : template.getInfosForBlock(BlockPos.ORIGIN, new StructurePlacementData(), rack))
                if (info.nbt() != null && info.nbt().contains(RackFill.FILL)) return true;
        return false;
    }

    private static boolean runsRackFill(MinecraftServer server, @Nullable JsonElement processors) {
        if (processors == null) return false;
        JsonObject list = processors.isJsonPrimitive() ? readJson(server, processorListFile(Identifier.of(processors.getAsString()))) : processors.getAsJsonObject();
        if (list == null || !list.has("processors")) return false;
        for (JsonElement processor : list.getAsJsonArray("processors"))
            if (MiddleEarth.id("rack_fill").toString().equals(processor.getAsJsonObject().get("processor_type").getAsString())) return true;
        return false;
    }

    private static Identifier processorListFile(Identifier list) {
        return Identifier.of(list.getNamespace(), "worldgen/processor_list/" + list.getPath() + ".json");
    }

    private static @Nullable JsonObject readJson(MinecraftServer server, Identifier file) {
        return server.getResourceManager().getResource(file).map(MineTests::readJson).orElse(null);
    }

    private static @Nullable JsonObject readJson(Resource resource) {
        try (Reader reader = resource.getReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException | RuntimeException exception) {
            return null;
        }
    }
    // a one-block template holding a single armour stand marked for the test table
    private static StructureTemplate standTemplate(ServerWorld world) {
        NbtCompound stand = new NbtCompound();
        stand.putString("id", "minecraft:armor_stand");
        stand.putString(RackFill.FILL, STAND_TABLE.toString());
        NbtCompound entity = new NbtCompound();
        entity.put("pos", doubles(0.5, 0, 0.5));
        entity.put("blockPos", ints(0, 0, 0));
        entity.put("nbt", stand);
        NbtCompound air = new NbtCompound();
        air.putString("Name", "minecraft:air");
        NbtCompound template = new NbtCompound();
        template.put("size", ints(1, 2, 1));
        template.put("palette", list(air));
        template.put("blocks", new NbtList());
        template.put("entities", list(entity));
        StructureTemplate placed = new StructureTemplate();
        placed.readNbt(world.getRegistryManager().getOrThrow(RegistryKeys.BLOCK), template);
        return placed;
    }

    private static NbtList list(NbtCompound only) {
        NbtList list = new NbtList();
        list.add(only);
        return list;
    }

    private static NbtList ints(int... values) {
        NbtList list = new NbtList();
        for (int value : values) list.add(NbtInt.of(value));
        return list;
    }

    private static NbtList doubles(double... values) {
        NbtList list = new NbtList();
        for (double value : values) list.add(NbtDouble.of(value));
        return list;
    }

    @GameTest
    public void standsFillByTheirPlacedPositionTurnedOrNotWithPartialSets(TestContext context) {
        ServerWorld world = context.getWorld();
        StructureTemplate template = standTemplate(world);
        BlockPos corner = context.getAbsolutePos(new BlockPos(1, 1, 1));
        boolean partial = false;
        for (int i = 0; i < STAND_PLACEMENTS; i++) {
            BlockRotation rotation = i % 2 == 0 ? BlockRotation.NONE : BlockRotation.CLOCKWISE_90;
            BlockPos origin = corner.add(i % STAND_ROW, 0, i / STAND_ROW);
            template.place(world, origin, origin, new StructurePlacementData().setRotation(rotation), world.getRandom(), Block.NOTIFY_LISTENERS);
            List<ArmorStandEntity> stands = world.getEntitiesByClass(ArmorStandEntity.class, new Box(origin).expand(1), stand -> true);
            context.assertTrue(stands.size() == 1, rotation + " at " + origin + " spawned " + stands.size() + " stands");
            ArmorStandEntity stand = stands.getFirst();
            NbtCompound marked = new NbtCompound();
            marked.putString(RackFill.FILL, STAND_TABLE.toString());
            marked.put("Pos", doubles(stand.getX(), stand.getY(), stand.getZ()));
            NbtCompound expected = StandFill.filled(marked, world.getSeed(), world.getRegistryManager()).getCompoundOrEmpty("equipment");
            int pieces = 0;
            for (EquipmentSlot slot : ARMOUR) {
                ItemStack worn = stand.getEquippedStack(slot);
                ItemStack wanted = expected.contains(slot.asString())
                        ? ItemStack.CODEC.parse(world.getRegistryManager().getOps(NbtOps.INSTANCE), expected.get(slot.asString())).getOrThrow() : ItemStack.EMPTY;
                context.assertTrue(ItemStack.areEqual(worn, wanted), rotation + " at " + origin + ": " + slot + " holds " + worn + ", seeded " + wanted);
                if (worn.isEmpty()) continue;
                pieces++;
                EquippableComponent equippable = worn.get(DataComponentTypes.EQUIPPABLE);
                context.assertTrue(equippable != null && equippable.slot() == slot && worn.getDamage() == 0, slot + " holds " + worn);
            }
            context.assertTrue(pieces >= 1, rotation + " at " + origin + " has no armour");
            context.assertTrue(stand.getCommandTags().contains(StandFill.TEMPLATE_STAND), rotation + " at " + origin + " isn't tagged as a template stand");
            partial |= pieces < ARMOUR.size();
            stand.discard();
        }
        context.assertTrue(partial, "every stand had a full set");
        context.complete();
    }

    @GameTest
    public void anUnmarkedStandIsLeftAsItWas(TestContext context) {
        NbtCompound stand = new NbtCompound();
        stand.putString("id", "minecraft:armor_stand");
        stand.put("Pos", doubles(1, 2, 3));
        context.assertTrue(StandFill.apply(stand, context.getWorld()) == stand, "an unmarked stand was changed");
        context.complete();
    }

    @GameTest
    public void aMarkedEntityThatIsNoStandIsLeftAsItWas(TestContext context) {
        NbtCompound zombie = new NbtCompound();
        zombie.putString("id", "minecraft:zombie");
        zombie.putString(RackFill.FILL, STAND_TABLE.toString());
        zombie.put("Pos", doubles(1, 2, 3));
        NbtCompound before = zombie.copy();
        context.assertTrue(StandFill.apply(zombie, context.getWorld()) == zombie && zombie.equals(before), "a marked zombie was changed");
        context.complete();
    }
}
