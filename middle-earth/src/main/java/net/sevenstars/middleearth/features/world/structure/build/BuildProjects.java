package net.sevenstars.middleearth.features.world.structure.build;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.JigsawBlock;
import net.minecraft.command.argument.BlockArgumentParser;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtList;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.resource.SynchronousResourceReloader;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.structure.PoolStructurePiece;
import net.minecraft.structure.StructurePiece;
import net.minecraft.structure.StructurePlacementData;
import net.minecraft.structure.StructureStart;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.structure.StructureTemplateManager;
import net.minecraft.structure.pool.SinglePoolElement;
import net.minecraft.structure.processor.StructureProcessor;
import net.minecraft.structure.processor.StructureProcessorList;
import net.minecraft.util.BlockMirror;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockBox;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.world.BlockView;
import net.minecraft.world.EmptyBlockView;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.smithing.rack.WeaponRackBlock;
import net.sevenstars.middleearth.features.world.structure.DoorProfiles;
import net.sevenstars.middleearth.features.world.structure.RackFill;
import net.sevenstars.middleearth.features.world.structure.RegionalStone;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

/**
 * The rooms a settlement may build into the rock after it is made. A settlement's room jigsaws that found no room hold a
 * fallback alcove; each such alcove is an anchor, the jigsaw it hangs from is where a project's room attaches, exactly
 * as the jigsaw assembler would have attached it. forStart lists the anchors of a settlement with the projects that
 * fit at each; placement, room, plan and blocks give the Builder the room's placement, its work (BuildFit) and the
 * blocks to set in order. Call on the server thread: templates are read through the server's template manager.
 */
public final class BuildProjects {
    // what a container or rack holds, left out when a room is put back
    private static final Set<String> CONTENTS = Set.of("Items", "LootTable", "LootTableSeed", "RecordItem", "Book", "item", RackFill.FILL);
    // a rack's slots are saved as weapon0, weapon1 and so on
    private static final Pattern RACK_WEAPON = Pattern.compile("weapon\\d+");
    private static final String FOLDER = "build_project";
    private static final String NAME = "name";
    private static final String FINAL_STATE = "final_state";
    private static final BlockRotation[] ROTATIONS = {BlockRotation.NONE, BlockRotation.CLOCKWISE_90, BlockRotation.CLOCKWISE_180, BlockRotation.COUNTERCLOCKWISE_90};

    private static volatile Map<Identifier, BuildProject> projects = Map.of();
    private static final Set<Identifier> WARNED = ConcurrentHashMap.newKeySet();

    /** jigsaw is the alcove's own jigsaw that joins it to its parent, facing into the parent; name is its jigsaw name */
    public record Anchor(BlockPos jigsaw, Direction facing, Identifier name, Identifier alcove, BlockPos alcoveOrigin, BlockBox alcoveBox) {}

    /** origin and data place the project's template, turned by rotation (never mirrored, as the jigsaw assembler never mirrors); box is where it stands */
    public record Placement(Identifier project, Identifier templateId, StructureTemplate template, StructurePlacementData data,
                            BlockRotation rotation, BlockMirror mirror, BlockPos origin, BlockBox box, Identifier processors) {}

    /** the room's cells as placed, each naming its final block in blocks */
    public record Room(List<BuildFit.Cell> cells, List<BlockState> blocks) {
        public BlockState block(BuildFit.Cell cell) {
            return blocks.get(cell.block());
        }
    }

    public record Option(Anchor anchor, List<Identifier> projects) {}

    private BuildProjects() {}

    public static void register() {
        ResourceLoader.get(ResourceType.SERVER_DATA).registerReloader(MiddleEarth.id("build_projects"), (SynchronousResourceReloader) BuildProjects::load);
    }

    private static void load(ResourceManager manager) {
        Map<Identifier, BuildProject> loaded = new HashMap<>();
        for (Map.Entry<Identifier, Resource> file : manager.findResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
            Identifier path = file.getKey();
            Identifier id = Identifier.of(path.getNamespace(), path.getPath().substring(FOLDER.length() + 1, path.getPath().length() - ".json".length()));
            try (Reader reader = file.getValue().getReader()) {
                JsonElement json = JsonParser.parseReader(reader);
                BuildProject.CODEC.parse(JsonOps.INSTANCE, json)
                        .ifSuccess(project -> loaded.put(id, project))
                        .ifError(error -> MiddleEarth.LOGGER.logWarn("Build project " + path + " doesn't read: " + error.message()));
            } catch (IOException | JsonParseException exception) {
                MiddleEarth.LOGGER.logWarn("Couldn't read build project " + path + ": " + exception);
            }
        }
        projects = Map.copyOf(loaded);
    }

    public static Map<Identifier, BuildProject> all() {
        return projects;
    }

    /** the anchors of a settlement's start, each with the projects of this structure that fit there */
    public static List<Option> forStart(StructureStart start, Identifier structure, StructureTemplateManager manager) {
        Set<Identifier> alcoves = new HashSet<>();
        for (BuildProject project : projects.values()) if (project.structures().contains(structure)) alcoves.addAll(project.replaces());
        List<BlockBox> boxes = new ArrayList<>();
        for (StructurePiece piece : start.getChildren()) boxes.add(piece.getBoundingBox());
        List<Option> options = new ArrayList<>();
        for (Anchor anchor : anchors(start, alcoves, manager)) {
            List<Identifier> fitting = new ArrayList<>();
            for (Map.Entry<Identifier, BuildProject> entry : projects.entrySet()) {
                BuildProject project = entry.getValue();
                if (!project.structures().contains(structure) || !project.replaces().contains(DoorProfiles.base(anchor.alcove()))) continue;
                Placement placement = placement(entry.getKey(), manager, anchor);
                if (placement != null && clearOf(placement.box(), anchor.alcoveBox(), boxes)) fitting.add(entry.getKey());
            }
            options.add(new Option(anchor, List.copyOf(fitting)));
        }
        return options;
    }

    private static boolean clearOf(BlockBox box, BlockBox alcove, List<BlockBox> boxes) {
        for (BlockBox other : boxes) if (!other.equals(alcove) && other.intersects(box)) return false;
        return true;
    }

    /** every placed alcove of these templates, by its jigsaw whose front cell lies in another piece of the start */
    public static List<Anchor> anchors(StructureStart start, Set<Identifier> alcoves, StructureTemplateManager manager) {
        List<Anchor> anchors = new ArrayList<>();
        for (StructurePiece piece : start.getChildren()) {
            if (!(piece instanceof PoolStructurePiece pool) || !(pool.getPoolElement() instanceof SinglePoolElement single)) continue;
            Identifier location = single.location.left().orElse(null);
            if (location == null || !alcoves.contains(DoorProfiles.base(location))) continue;
            StructureTemplate template = manager.getTemplateOrBlank(location);
            for (StructureTemplate.StructureBlockInfo jigsaw : jigsaws(template, pool.getPos(), pool.getRotation())) {
                Direction facing = JigsawBlock.getFacing(jigsaw.state());
                if (facing.getAxis().isVertical()) continue;
                BlockPos front = jigsaw.pos().offset(facing);
                if (!inOtherPiece(start, piece, front)) continue;
                anchors.add(new Anchor(jigsaw.pos(), facing, name(jigsaw), location, pool.getPos(), piece.getBoundingBox()));
                break;
            }
        }
        return anchors;
    }

    private static boolean inOtherPiece(StructureStart start, StructurePiece self, BlockPos pos) {
        for (StructurePiece piece : start.getChildren()) if (piece != self && piece.getBoundingBox().contains(pos)) return true;
        return false;
    }

    /**
     * the project's template, as the copy for the anchor's doorway, turned and moved so its jigsaw of the anchor's name
     * takes the alcove's jigsaw's place; null when it has none, or has no copy for that doorway
     */
    public static @Nullable Placement placement(Identifier project, StructureTemplateManager manager, Anchor anchor) {
        BuildProject data = projects.get(project);
        if (data == null) return null;
        Identifier template = DoorProfiles.variant(data.template(), anchor.name());
        if (manager.getTemplate(template).isEmpty()) {
            if (WARNED.add(template)) MiddleEarth.LOGGER.logWarn("Build project " + project + " has no room " + template + " for a doorway joined by " + anchor.name());
            return null;
        }
        return placement(project, template, data.processors(), manager, anchor);
    }

    /** as above for any template with a jigsaw of the anchor's name, placed with these processors */
    public static @Nullable Placement placement(Identifier project, Identifier templateId, Identifier processors, StructureTemplateManager manager, Anchor anchor) {
        StructureTemplate template = manager.getTemplateOrBlank(templateId);
        for (BlockRotation rotation : ROTATIONS) {
            for (StructureTemplate.StructureBlockInfo jigsaw : jigsaws(template, BlockPos.ORIGIN, rotation)) {
                if (!name(jigsaw).equals(anchor.name())) continue;
                if (JigsawBlock.getFacing(jigsaw.state()) != anchor.facing()) continue;
                BlockPos origin = anchor.jigsaw().subtract(jigsaw.pos());
                StructurePlacementData placement = new StructurePlacementData().setRotation(rotation);
                return new Placement(project, templateId, template, placement, rotation, BlockMirror.NONE, origin, template.calculateBoundingBox(placement, origin), processors);
            }
        }
        return null;
    }

    /** the room's cells where it would stand, as its pools would place it in this settlement's start (see placedInfos) */
    public static Room room(Placement placement, StructureStart start, ServerWorld world) {
        List<BuildFit.Cell> cells = new ArrayList<>();
        List<BlockState> blocks = new ArrayList<>();
        Map<BlockState, Integer> index = new HashMap<>();
        for (StructureTemplate.StructureBlockInfo info : placedInfos(placement, start, world)) {
            BlockState state = info.state();
            int block = index.computeIfAbsent(state, added -> {
                blocks.add(added);
                return blocks.size() - 1;
            });
            cells.add(new BuildFit.Cell(info.pos().getX(), info.pos().getY(), info.pos().getZ(), !state.isAir(), block));
        }
        return new Room(List.copyOf(cells), List.copyOf(blocks));
    }

    /** the work of building the room at its anchor: what to dig and fill, from where; see BuildFit */
    public static BuildFit.Plan plan(Placement placement, Room room, Anchor anchor, List<BlockBox> pieces, BuildFit.Solid solid, BuildFit.SurfaceTop surface) {
        List<BuildFit.Box> others = new ArrayList<>();
        for (BlockBox piece : pieces) others.add(box(piece));
        BuildFit.Pos entrance = new BuildFit.Pos(anchor.jigsaw().getX(), anchor.jigsaw().getY(), anchor.jigsaw().getZ());
        return BuildFit.plan(room.cells(), box(placement.box()), box(anchor.alcoveBox()), others, entrance, solid, surface);
    }

    /** BuildFit.stillFits with the room's own blocks read from the world; owned covers player and project blocks alike */
    public static BuildFit.Check stillFits(BuildFit.Plan plan, Room room, BlockView world, BuildFit.Solid solid, BuildFit.Owned owned) {
        BlockPos.Mutable at = new BlockPos.Mutable();
        return BuildFit.stillFits(plan, solid, owned, cell -> world.getBlockState(at.set(cell.x(), cell.y(), cell.z())).equals(room.block(cell)));
    }

    /**
     * the blocks to place, bottom layer up and within a layer whole blocks before the rest (torches, doors, ladders and
     * the like, which hang on them), with their block-entity data; air is left out
     */
    public static List<StructureTemplate.StructureBlockInfo> blocks(Placement placement, StructureStart start, ServerWorld world) {
        List<StructureTemplate.StructureBlockInfo> blocks = new ArrayList<>();
        for (StructureTemplate.StructureBlockInfo info : placedInfos(placement, start, world)) if (!info.state().isAir()) blocks.add(info);
        blocks.sort(Comparator.<StructureTemplate.StructureBlockInfo>comparingInt(info -> info.pos().getY())
                .thenComparing(info -> !info.state().isFullCube(EmptyBlockView.INSTANCE, BlockPos.ORIGIN))
                .thenComparingInt(info -> info.pos().getX())
                .thenComparingInt(info -> info.pos().getZ()));
        return blocks;
    }

    /**
     * the blocks to put back when a built room is repaired or rebuilt: as blocks(), but every container comes back
     * empty, with no loot table, and every rack unfilled, so a repair never restocks what was taken
     */
    public static List<StructureTemplate.StructureBlockInfo> repairBlocks(Placement placement, StructureStart start, ServerWorld world) {
        return emptied(blocks(placement, start, world));
    }

    public static List<StructureTemplate.StructureBlockInfo> emptied(List<StructureTemplate.StructureBlockInfo> blocks) {
        List<StructureTemplate.StructureBlockInfo> emptied = new ArrayList<>(blocks.size());
        for (StructureTemplate.StructureBlockInfo info : blocks)
            emptied.add(info.nbt() == null ? info : new StructureTemplate.StructureBlockInfo(info.pos(), info.state(), emptied(info)));
        return emptied;
    }

    // a weapon slot key is dropped only from a rack; any other block entity keeps its own keys of that name
    private static NbtCompound emptied(StructureTemplate.StructureBlockInfo info) {
        boolean rack = info.state().getBlock() instanceof WeaponRackBlock;
        NbtCompound copy = info.nbt().copy();
        for (String key : info.nbt().getKeys()) if (CONTENTS.contains(key) || rack && RACK_WEAPON.matcher(key).matches()) copy.remove(key);
        return copy;
    }

    // every cell the template sets as placed, structure voids left out, jigsaws turned to their final state, then run
    // through the project's processor list as its pools run it, with the regional stone of the start's own biome as at
    // worldgen; a cell a processor drops keeps whatever the world has there, as at worldgen
    private static List<StructureTemplate.StructureBlockInfo> placedInfos(Placement placement, StructureStart start, ServerWorld world) {
        List<StructureTemplate.StructureBlockInfo> infos = finalInfos(placement, world.getRegistryManager().getOrThrow(RegistryKeys.BLOCK));
        StructureProcessorList processors = world.getRegistryManager().getOrThrow(RegistryKeys.PROCESSOR_LIST).getOptionalValue(placement.processors()).orElse(null);
        if (processors == null) {
            if (!placement.processors().equals(BuildProject.NO_PROCESSORS)) MiddleEarth.LOGGER.logWarn("Build project " + placement.project() + " names no processor list " + placement.processors());
            return infos;
        }
        StructurePlacementData data = new StructurePlacementData();
        for (StructureProcessor processor : processors.getList()) data.addProcessor(processor);
        RegionalStone.beginPlacing(world, world.getChunkManager().getChunkGenerator(), start);
        try {
            return StructureTemplate.process(world, BlockPos.ORIGIN, placement.origin(), data, infos);
        } finally {
            RegionalStone.endPlacing();
        }
    }

    private static List<StructureTemplate.StructureBlockInfo> finalInfos(Placement placement, RegistryWrapper<Block> registry) {
        List<StructureTemplate.StructureBlockInfo> infos = new ArrayList<>();
        for (Block block : paletteBlocks(placement.template())) {
            if (block == Blocks.STRUCTURE_VOID) continue;
            for (StructureTemplate.StructureBlockInfo info : placement.template().getInfosForBlock(placement.origin(), placement.data(), block)) {
                infos.add(block == Blocks.JIGSAW ? new StructureTemplate.StructureBlockInfo(info.pos(), finalState(info, registry), null) : info);
            }
        }
        return infos;
    }

    private static BlockState finalState(StructureTemplate.StructureBlockInfo jigsaw, RegistryWrapper<Block> registry) {
        String state = jigsaw.nbt() == null ? "" : jigsaw.nbt().getString(FINAL_STATE, "");
        if (state.isEmpty()) return Blocks.AIR.getDefaultState();
        try {
            return BlockArgumentParser.block(registry, state, true).blockState();
        } catch (CommandSyntaxException exception) {
            MiddleEarth.LOGGER.logWarn("A jigsaw at " + jigsaw.pos() + " leaves " + state + ", which is no block; air is used");
            return Blocks.AIR.getDefaultState();
        }
    }

    /** where a position in the project's template stands in the placed room, by the same transform as its blocks */
    public static BlockPos placedAt(Placement placement, BlockPos inTemplate) {
        return StructureTemplate.transform(placement.data(), inTemplate).add(placement.origin());
    }

    public static BuildFit.Box box(BlockBox box) {
        return new BuildFit.Box(box.getMinX(), box.getMinY(), box.getMinZ(), box.getMaxX(), box.getMaxY(), box.getMaxZ());
    }

    private static List<StructureTemplate.StructureBlockInfo> jigsaws(StructureTemplate template, BlockPos origin, BlockRotation rotation) {
        return template.getInfosForBlock(origin, new StructurePlacementData().setRotation(rotation), Blocks.JIGSAW);
    }

    private static Identifier name(StructureTemplate.StructureBlockInfo jigsaw) {
        String name = jigsaw.nbt() == null ? "" : jigsaw.nbt().getString(NAME, "");
        Identifier id = Identifier.tryParse(name);
        return id == null ? Identifier.ofVanilla("empty") : id;
    }

    // the blocks a template uses, from its saved palette
    private static Set<Block> paletteBlocks(StructureTemplate template) {
        NbtCompound saved = template.writeNbt(new NbtCompound());
        Set<Block> blocks = new HashSet<>();
        addPalette(saved.getListOrEmpty("palette"), blocks);
        NbtList palettes = saved.getListOrEmpty("palettes");
        for (int i = 0; i < palettes.size(); i++) addPalette(palettes.getListOrEmpty(i), blocks);
        return blocks;
    }

    private static void addPalette(NbtList palette, Set<Block> blocks) {
        for (NbtElement entry : palette) {
            if (!(entry instanceof NbtCompound state)) continue;
            Identifier id = Identifier.tryParse(state.getString("Name", ""));
            if (id != null) blocks.add(Registries.BLOCK.get(id));
        }
    }
}
