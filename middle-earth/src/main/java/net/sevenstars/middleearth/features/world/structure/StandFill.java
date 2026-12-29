package net.sevenstars.middleearth.features.world.structure;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtList;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.NbtString;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.resource.SynchronousResourceReloader;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.ServerWorldAccess;
import net.minecraft.world.StructureWorldAccess;
import net.sevenstars.middleearth.MiddleEarth;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;

/**
 * Armour for the stands of generated and built rooms, the entity side of {@link RackFill}. A template saves a stand
 * with "fill": a table id in its entity NBT; the stand is given, slot by slot with each slot's chance and never fewer
 * than the table's min, a piece from that slot's weighted items, written into the stand's "equipment" map. The seed is
 * the world seed and the block of the stand's final, transformed position, the same in worldgen and in the Builder.
 * Only armour stands are filled; a filled stand is tagged middle-earth.template_stand for its settlement to claim.
 * Worldgen reaches it through a mixin on StructureTemplate.spawnEntities (require = 1, so a mapping change fails at
 * startup); it runs on worldgen threads and reads only the loaded tables, the registries and the NBT given, never the
 * world. Tables are data/<namespace>/stand_fill/<path>.json: {"slots": {"head": {"chance", "items"}, ...}, "min"}.
 */
public final class StandFill {
    private static final String FOLDER = "stand_fill";
    private static final String EQUIPMENT = "equipment";
    private static final String POS = "Pos";
    private static final String ID = "id";
    private static final String TAGS = "Tags";
    private static final Identifier ARMOR_STAND = Registries.ENTITY_TYPE.getId(EntityType.ARMOR_STAND);
    /** an entity tag on every stand filled from a template: a settlement's survey claims the tagged stands in its pieces */
    public static final String TEMPLATE_STAND = "middle-earth.template_stand";

    public record Slot(float chance, List<RackFill.Choice> items) {
        public static final Codec<Slot> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0, 1).optionalFieldOf("chance", 0.5F).forGetter(Slot::chance),
                RackFill.Choice.CODEC.listOf(1, Integer.MAX_VALUE).fieldOf("items").forGetter(Slot::items)
        ).apply(i, Slot::new));
    }

    public record Table(Map<EquipmentSlot, Slot> slots, int min, float wearLow, float wearHigh) {
        public static final Codec<Table> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.unboundedMap(EquipmentSlot.CODEC, Slot.CODEC).fieldOf("slots").forGetter(Table::slots),
                Codec.intRange(0, 6).optionalFieldOf("min", 1).forGetter(Table::min),
                RackFill.Table.WEAR.optionalFieldOf("wear", List.of(0F, 0F)).forGetter(t -> List.of(t.wearLow(), t.wearHigh()))
        ).apply(i, (slots, min, wear) -> new Table(slots, min, wear.get(0), wear.get(1))));
    }

    private static volatile Map<Identifier, Table> tables = Map.of();

    private StandFill() {}

    public static void register() {
        ResourceLoader.get(ResourceType.SERVER_DATA).registerReloader(MiddleEarth.id(FOLDER), (SynchronousResourceReloader) StandFill::load);
    }

    /** the entity NBT with its stand filled, if it is a marked armour stand; any other NBT comes back as it was */
    public static NbtCompound apply(NbtCompound nbt, ServerWorldAccess world) {
        if (!nbt.contains(RackFill.FILL)) return nbt;
        if (!ARMOR_STAND.toString().equals(nbt.getString(ID, ""))) {
            RackFill.warnOnce("A template's " + nbt.getString(ID, "entity") + " is marked for a stand fill, which only armour stands take");
            return nbt;
        }
        long seed = world instanceof StructureWorldAccess access ? access.getSeed() : 0L;
        return filled(nbt, seed, world.getRegistryManager());
    }

    /** the same, with the seed given; the stand's position is read from the NBT's Pos */
    public static NbtCompound filled(NbtCompound nbt, long worldSeed, RegistryWrapper.WrapperLookup registries) {
        NbtCompound copy = nbt.copy();
        Identifier tableId = Identifier.tryParse(copy.getString(RackFill.FILL, ""));
        copy.remove(RackFill.FILL);
        Table table = tableId == null ? null : tables.get(tableId);
        BlockPos at = Vec3d.CODEC.parse(NbtOps.INSTANCE, copy.get(POS)).result().map(BlockPos::ofFloored).orElse(null);
        if (table == null || at == null) {
            RackFill.warnOnce("A stand fill names no table " + tableId + " or has no position");
            return copy;
        }
        List<Map.Entry<EquipmentSlot, Slot>> slots = ordered(table);
        float[] chances = new float[slots.size()];
        for (int i = 0; i < chances.length; i++) chances[i] = slots.get(i).getValue().chance();
        SplittableRandom random = RackFill.randomAt(worldSeed, at);
        boolean[] filled = RackFill.choose(chances, table.min(), random);
        NbtCompound equipment = copy.getCompoundOrEmpty(EQUIPMENT).copy();
        for (int i = 0; i < filled.length; i++) {
            if (!filled[i]) continue;
            EquipmentSlot slot = slots.get(i).getKey();
            ItemStack piece = RackFill.pick(slots.get(i).getValue().items(), tableId, random, stack -> suits(stack, slot));
            if (piece.isEmpty()) continue;
            RackFill.wear(piece, table.wearLow(), table.wearHigh(), random);
            ItemStack.CODEC.encodeStart(registries.getOps(NbtOps.INSTANCE), piece).ifSuccess(encoded -> equipment.put(slot.asString(), encoded));
        }
        copy.put(EQUIPMENT, equipment);
        NbtList tags = copy.getListOrEmpty(TAGS).copy();
        tags.add(NbtString.of(TEMPLATE_STAND));
        copy.put(TAGS, tags);
        return copy;
    }

    // slots in the game's own order, so a table's key order never changes the result
    private static List<Map.Entry<EquipmentSlot, Slot>> ordered(Table table) {
        return table.slots().entrySet().stream().sorted(Map.Entry.comparingByKey()).toList();
    }

    // an armour piece goes only where it is worn; a hand takes anything
    private static boolean suits(ItemStack stack, EquipmentSlot slot) {
        if (slot.getType() == EquipmentSlot.Type.HAND) return true;
        EquippableComponent equippable = stack.get(DataComponentTypes.EQUIPPABLE);
        return equippable != null && equippable.slot() == slot;
    }

    private static void load(ResourceManager manager) {
        Map<Identifier, Table> loaded = new HashMap<>();
        for (Map.Entry<Identifier, Resource> file : manager.findResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
            Identifier path = file.getKey();
            Identifier id = Identifier.of(path.getNamespace(), path.getPath().substring(FOLDER.length() + 1, path.getPath().length() - ".json".length()));
            try (Reader reader = file.getValue().getReader()) {
                JsonElement json = JsonParser.parseReader(reader);
                Table.CODEC.parse(JsonOps.INSTANCE, json)
                        .ifSuccess(table -> loaded.put(id, table))
                        .ifError(error -> MiddleEarth.LOGGER.logWarn("Stand fill table " + path + " doesn't read: " + error.message()));
            } catch (IOException | JsonParseException exception) {
                MiddleEarth.LOGGER.logWarn("Couldn't read stand fill table " + path + ": " + exception);
            }
        }
        tables = Map.copyOf(loaded);
    }
}
