package net.sevenstars.middleearth.features.npcs.routine;

import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.entity.EntityType;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.resource.SynchronousResourceReloader;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.world.settlement.Demand;
import net.sevenstars.middleearth.features.world.settlement.HerdBook;
import net.sevenstars.middleearth.features.world.settlement.SettlementNeeds;

import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * What a settlement hunter brings home from one kill, read from data/<namespace>/hunt_yields/*.json:
 * {"entity": "minecraft:cow", "yields": [{"item": "minecraft:beef", "count": 3}, {"item": "minecraft:leather", "count": 2}]}.
 * The first yield is the load in hand and the rest travel with it. A broken file or unknown item is warned about and
 * skipped, and an animal with no file brings home its meat alone. Read on the server only.
 */
public final class HuntYields {
    private static final String FOLDER = "hunt_yields";
    public static final int MAX_YIELDS = 4;
    private static final int MAX_COUNT = 64;
    // A Master's kill is cut and kept better: half as much again of each part
    public static final double MASTER_YIELD = 1.5;

    public record Yield(Identifier item, int count) {
        static final Codec<Yield> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("item").forGetter(Yield::item),
                Codec.intRange(1, MAX_COUNT).fieldOf("count").forGetter(Yield::count)
        ).apply(i, Yield::new));
    }

    public record Entry(Identifier entity, List<Yield> yields) {
        public static final Codec<Entry> CODEC = RecordCodecBuilder.create(i -> i.group(
                Identifier.CODEC.fieldOf("entity").forGetter(Entry::entity),
                Yield.CODEC.listOf(1, MAX_YIELDS).fieldOf("yields").forGetter(Entry::yields)
        ).apply(i, Entry::new));
    }

    private static volatile Map<Identifier, List<Yield>> yields = Map.of();

    private HuntYields() {}

    public static void register() {
        ResourceLoader.get(ResourceType.SERVER_DATA).registerReloader(MiddleEarth.id(FOLDER),
                (SynchronousResourceReloader) HuntYields::load);
    }

    private static void load(ResourceManager manager) {
        Map<Identifier, List<Yield>> loaded = new HashMap<>();
        for(Map.Entry<Identifier, Resource> file : manager.findResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
            read(file.getKey(), file.getValue()).ifPresent(entry -> {
                List<Yield> known = known(file.getKey(), entry.yields());
                if(!known.isEmpty() && loaded.put(entry.entity(), known) != null)
                    MiddleEarth.LOGGER.logWarn("Hunt yields file " + file.getKey() + " repeats " + entry.entity() + "; the later file wins");
            });
        }
        yields = Map.copyOf(loaded);
    }

    private static List<Yield> known(Identifier path, List<Yield> listed) {
        List<Yield> known = new ArrayList<>(listed.size());
        for(Yield yield : listed) {
            if(Registries.ITEM.containsId(yield.item()))
                known.add(yield);
            else
                MiddleEarth.LOGGER.logWarn("Hunt yields file " + path + " names an unknown item " + yield.item() + "; left out");
        }
        return List.copyOf(known);
    }

    private static Optional<Entry> read(Identifier path, Resource resource) {
        try(Reader reader = resource.getReader()) {
            return parse(path, reader);
        } catch(IOException exception) {
            MiddleEarth.LOGGER.logWarn("Couldn't read hunt yields file " + path + "; skipped: " + exception);
            return Optional.empty();
        }
    }

    /** One file's entry, or empty (warned about) when it doesn't parse. */
    public static Optional<Entry> parse(Identifier path, Reader reader) {
        try {
            DataResult<Entry> result = Entry.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader));
            result.error().ifPresent(error -> MiddleEarth.LOGGER.logWarn("Hunt yields file " + path + " is invalid; skipped: " + error.message()));
            return result.result();
        } catch(JsonParseException exception) {
            MiddleEarth.LOGGER.logWarn("Couldn't read hunt yields file " + path + "; skipped: " + exception);
            return Optional.empty();
        }
    }

    /** A Master's count of one part of a kill: half as much again, with the fraction a chance of one more. */
    public static int masterCount(int count, int max, double roll) {
        double share = count * MASTER_YIELD;
        int whole = (int) Math.floor(share);
        return Math.min(max, whole + (roll < share - whole ? 1 : 0));
    }

    /** The kill's load, the stack for the hand first; just its meat when it has no file or no known item. */
    public static List<ItemStack> loadOf(EntityType<?> kill) {
        List<ItemStack> load = new ArrayList<>();
        for(Yield yield : yields.getOrDefault(Registries.ENTITY_TYPE.getId(kill), List.of()))
            load.add(new ItemStack(Registries.ITEM.get(yield.item()), yield.count()));
        if(load.isEmpty())
            load.add(new ItemStack(RoutineGame.meatOf(kill)));
        return load;
    }

    /** The item ids a kill of this kind yields, to match against demand. */
    public static List<Identifier> goodsOf(EntityType<?> kind) {
        List<Yield> found = yields.get(Registries.ENTITY_TYPE.getId(kind));
        if(found == null)
            return List.of(Registries.ITEM.getId(RoutineGame.meatOf(kind)));
        List<Identifier> goods = new ArrayList<>(found.size());
        for(Yield yield : found)
            goods.add(yield.item());
        return goods;
    }

    /** Whether a kill of any kind with a yields file would go towards one of the open demands. */
    public static boolean fillsAny(List<Demand> open, SettlementNeeds.Goods tags) {
        if(open.isEmpty())
            return false;
        for(List<Yield> listed : yields.values()) {
            List<Identifier> goods = new ArrayList<>(listed.size());
            for(Yield yield : listed)
                goods.add(yield.item());
            if(HerdBook.demandScore(goods, open, tags) > 0)
                return true;
        }
        return false;
    }
}
