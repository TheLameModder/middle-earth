package net.sevenstars.middleearth.features.world.structure;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.block.BlockState;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.nbt.NbtOps;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.resource.SynchronousResourceReloader;
import net.minecraft.structure.StructurePlacementData;
import net.minecraft.structure.StructureTemplate;
import net.minecraft.structure.processor.StructureProcessor;
import net.minecraft.structure.processor.StructureProcessorType;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.StructureWorldAccess;
import net.minecraft.world.WorldView;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.smithing.rack.WeaponRackBlock;
import net.sevenstars.middleearth.features.smithing.rack.WeaponRackBlockEntity;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Predicate;

/**
 * Weapons for the racks of generated and built rooms. A template saves a rack empty with "fill": a table id; this
 * processor fills that rack, slot by slot with the table's chance, never fewer than its min, from weighted items or
 * item tags, worn by its wear range (none by default). The choice is seeded by the world seed and the rack's world
 * position, so a rack is the same however and whenever its room is placed. Every faction's regional processor list
 * carries one {"processor_type": "middle-earth:rack_fill"} entry; MineTests fails on a marked rack without it.
 * Tables are data/<namespace>/rack_fill/<path>.json.
 */
public final class RackFill extends StructureProcessor {
    public static final String FILL = "fill";
    private static final String FOLDER = "rack_fill";
    private static final String WEAPON = "weapon";
    private static final long POSITION_MIX = 0x9E3779B97F4A7C15L;

    public static final RackFill INSTANCE = new RackFill();
    public static final MapCodec<RackFill> CODEC = MapCodec.unit(INSTANCE);
    public static final StructureProcessorType<RackFill> TYPE = () -> CODEC;

    /** one weighted choice: an item, or any item of a tag */
    public record Choice(Optional<Identifier> item, Optional<Identifier> tag, int weight) {
        private static final Codec<Choice> FIELDS = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.optionalFieldOf("item").forGetter(Choice::item),
                Identifier.CODEC.optionalFieldOf("tag").forGetter(Choice::tag),
                Codec.intRange(1, 1000).optionalFieldOf("weight", 1).forGetter(Choice::weight)
        ).apply(i, Choice::new));
        public static final Codec<Choice> CODEC = FIELDS.validate(choice -> choice.item().isPresent() != choice.tag().isPresent()
                ? DataResult.success(choice) : DataResult.error(() -> "a rack choice needs one of item or tag"));
    }

    public record Table(List<Choice> items, float chance, int min, float wearLow, float wearHigh) {
        static final Codec<List<Float>> WEAR = Codec.floatRange(0, 1).listOf().validate(wear -> wear.size() == 2 && wear.get(0) <= wear.get(1)
                ? DataResult.success(wear) : DataResult.error(() -> "wear is [low, high] with low <= high"));
        public static final Codec<Table> CODEC = RecordCodecBuilder.create(i -> i.group(
                Choice.CODEC.listOf(1, Integer.MAX_VALUE).fieldOf("items").forGetter(Table::items),
                Codec.floatRange(0, 1).optionalFieldOf("chance", 0.6F).forGetter(Table::chance),
                Codec.intRange(0, 64).optionalFieldOf("min", 1).forGetter(Table::min),
                WEAR.optionalFieldOf("wear", List.of(0F, 0F)).forGetter(t -> List.of(t.wearLow(), t.wearHigh()))
        ).apply(i, (items, chance, min, wear) -> new Table(items, chance, min, wear.get(0), wear.get(1))));

    }

    private static volatile Map<Identifier, Table> tables = Map.of();
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    private RackFill() {}

    public static void register() {
        Registry.register(Registries.STRUCTURE_PROCESSOR, MiddleEarth.id(FOLDER), TYPE);
        ResourceLoader.get(ResourceType.SERVER_DATA).registerReloader(MiddleEarth.id(FOLDER), (SynchronousResourceReloader) RackFill::load);
    }

    /** which of a rack's slots hold a weapon: each with the chance, then more at random until min are filled */
    public static boolean[] choose(int slots, float chance, int min, SplittableRandom random) {
        float[] chances = new float[slots];
        Arrays.fill(chances, chance);
        return choose(chances, min, random);
    }

    /** the same with a chance per slot, as an armour stand's slots have */
    public static boolean[] choose(float[] chances, int min, SplittableRandom random) {
        int slots = chances.length;
        boolean[] filled = new boolean[slots];
        int count = 0;
        for (int i = 0; i < slots; i++) if (random.nextFloat() < chances[i]) {
            filled[i] = true;
            count++;
        }
        for (int need = Math.min(min, slots); count < need; count++) {
            int pick = random.nextInt(slots - count);
            for (int i = 0; i < slots; i++) if (!filled[i] && pick-- == 0) {
                filled[i] = true;
                break;
            }
        }
        return filled;
    }

    public static SplittableRandom randomAt(long worldSeed, BlockPos pos) {
        return new SplittableRandom(worldSeed ^ pos.asLong() * POSITION_MIX);
    }

    @Override
    public StructureTemplate.StructureBlockInfo process(WorldView world, BlockPos pos, BlockPos pivot, StructureTemplate.StructureBlockInfo original,
                                                        StructureTemplate.StructureBlockInfo current, StructurePlacementData data) {
        if (current == null || current.nbt() == null || !current.nbt().contains(FILL)) return current;
        NbtCompound nbt = current.nbt().copy();
        Identifier table = Identifier.tryParse(nbt.getString(FILL, ""));
        nbt.remove(FILL);
        if (current.state().getBlock() instanceof WeaponRackBlock rack && table != null) {
            long seed = world instanceof StructureWorldAccess access ? access.getSeed() : 0L;
            fill(nbt, table, rack.slots().length, randomAt(seed, current.pos()), world.getRegistryManager());
        } else {
            warnOnce("A rack fill at " + current.pos() + " is on " + current.state() + " or names no table");
        }
        return new StructureTemplate.StructureBlockInfo(current.pos(), current.state(), nbt);
    }

    private static void fill(NbtCompound nbt, Identifier tableId, int slots, SplittableRandom random, RegistryWrapper.WrapperLookup registries) {
        Table table = tables.get(tableId);
        if (table == null) {
            warnOnce("No rack fill table " + tableId);
            return;
        }
        boolean[] filled = choose(slots, table.chance(), table.min(), random);
        for (int slot = 0; slot < slots; slot++) {
            if (!filled[slot]) continue;
            ItemStack stack = pick(table.items(), tableId, random, WeaponRackBlockEntity::fits);
            if (stack.isEmpty()) continue;
            wear(stack, table, random);
            String key = WEAPON + slot;
            ItemStack.CODEC.encodeStart(registries.getOps(NbtOps.INSTANCE), stack).ifSuccess(encoded -> nbt.put(key, encoded));
        }
    }

    /**
     * one weighted choice among those that give an item fitting here, as a stack; a choice that names no item, or none
     * that fits, is warned of once and left out of the draw, so a slot chosen to be filled is filled whenever any can be
     */
    static ItemStack pick(List<Choice> items, Identifier tableId, SplittableRandom random, Predicate<ItemStack> fits) {
        List<Choice> usable = new ArrayList<>();
        List<List<Item>> candidates = new ArrayList<>();
        int total = 0;
        for (Choice choice : items) {
            List<Item> fitting = fitting(choice, fits);
            if (fitting.isEmpty()) {
                warnOnce("Fill table " + tableId + " has " + choice.item().or(choice::tag).orElseThrow() + ", which is no item or doesn't fit where it's listed");
                continue;
            }
            usable.add(choice);
            candidates.add(fitting);
            total += choice.weight();
        }
        if (usable.isEmpty()) return ItemStack.EMPTY;
        int roll = random.nextInt(total);
        for (int i = 0; i < usable.size(); i++) {
            roll -= usable.get(i).weight();
            if (roll >= 0) continue;
            List<Item> fitting = candidates.get(i);
            return new ItemStack(fitting.get(random.nextInt(fitting.size())));
        }
        return ItemStack.EMPTY;
    }

    // the items a choice may give here: its item, or its tag's items, that fit
    private static List<Item> fitting(Choice choice, Predicate<ItemStack> fits) {
        List<Item> fitting = new ArrayList<>();
        if (choice.item().isPresent()) {
            Registries.ITEM.getOptionalValue(choice.item().get()).filter(item -> fits.test(new ItemStack(item))).ifPresent(fitting::add);
            return fitting;
        }
        for (RegistryEntry<Item> entry : Registries.ITEM.iterateEntries(TagKey.of(RegistryKeys.ITEM, choice.tag().orElseThrow())))
            if (fits.test(new ItemStack(entry.value()))) fitting.add(entry.value());
        return fitting;
    }

    private static void wear(ItemStack stack, Table table, SplittableRandom random) {
        wear(stack, table.wearLow(), table.wearHigh(), random);
    }

    // damage within the wear range, never so much that the item breaks
    static void wear(ItemStack stack, float wearLow, float wearHigh, SplittableRandom random) {
        if (!stack.isDamageable() || wearHigh <= 0) return;
        float worn = wearLow + random.nextFloat() * (wearHigh - wearLow);
        stack.setDamage(Math.clamp(Math.round(stack.getMaxDamage() * worn), 0, stack.getMaxDamage() - 1));
    }

    static void warnOnce(String message) {
        if (WARNED.add(message)) MiddleEarth.LOGGER.logWarn(message);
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
                        .ifError(error -> MiddleEarth.LOGGER.logWarn("Rack fill table " + path + " doesn't read: " + error.message()));
            } catch (IOException | JsonParseException exception) {
                MiddleEarth.LOGGER.logWarn("Couldn't read rack fill table " + path + ": " + exception);
            }
        }
        tables = Map.copyOf(loaded);
        WARNED.clear();
    }

    @Override
    protected StructureProcessorType<?> getType() {
        return TYPE;
    }
}
