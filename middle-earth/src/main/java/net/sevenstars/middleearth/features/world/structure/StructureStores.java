package net.sevenstars.middleearth.features.world.structure;

import com.google.gson.JsonElement;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.fabricmc.fabric.api.resource.v1.ResourceLoader;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.resource.ResourceType;
import net.minecraft.resource.SynchronousResourceReloader;
import net.minecraft.structure.PoolStructurePiece;
import net.minecraft.structure.pool.SinglePoolElement;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.special.structureManager.features.NestSurvey;
import net.sevenstars.middleearth.resources.datas.structure_features.StructureFeatureData.Store;

import java.io.IOException;
import java.io.Reader;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import java.util.function.UnaryOperator;

/**
 * Hand-written corrections to the stores a template's containers are guessed to be. One file per template,
 * data/<namespace>/structure_stores/<template path>.json, holds {"stores": [entries]} in template-local positions. An
 * entry at a guessed store's position replaces it (or drops it with "remove"); slots and anchors, which are empty
 * places by design, are added. A goods entry where no container was found is not on a container: it is logged once and
 * skipped. Merging takes the guessed stores in world positions and runs the entries through the same transform as the
 * blocks they name. The overlays are swapped in whole on reload; onReload listeners then run so surveys are redone.
 */
public final class StructureStores {
    private static final String FOLDER = "structure_stores";

    /** one correction: kind (and goods, station) to set a store, or remove to drop the one guessed at pos */
    public record Entry(BlockPos pos, Optional<Store.Kind> kind, List<Identifier> goods, Optional<BlockPos> station, boolean remove) {
        private static final Codec<Entry> FIELDS = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("pos").forGetter(Entry::pos),
                Store.Kind.CODEC.optionalFieldOf("kind").forGetter(Entry::kind),
                Identifier.CODEC.listOf().optionalFieldOf("goods", List.of()).forGetter(Entry::goods),
                BlockPos.CODEC.optionalFieldOf("station").forGetter(Entry::station),
                Codec.BOOL.optionalFieldOf("remove", false).forGetter(Entry::remove)
        ).apply(i, Entry::new));
        public static final Codec<Entry> CODEC = FIELDS.validate(entry -> entry.remove() || entry.kind().isPresent()
                ? DataResult.success(entry) : DataResult.error(() -> "a store at " + entry.pos() + " needs a kind or \"remove\": true"));

        Store placed(UnaryOperator<BlockPos> toWorld) {
            return new Store(toWorld.apply(pos), kind.orElseThrow(), goods, station.map(toWorld));
        }
    }

    private record Overlay(List<Entry> stores) {
        static final Codec<Overlay> CODEC = RecordCodecBuilder.create(i -> i.group(
                Entry.CODEC.listOf().fieldOf("stores").forGetter(Overlay::stores)
        ).apply(i, Overlay::new));
    }

    private static volatile Map<Identifier, List<Entry>> overlays = Map.of();
    private static final List<Runnable> RELOADED = new CopyOnWriteArrayList<>();
    private static final Set<String> WARNED = ConcurrentHashMap.newKeySet();

    private StructureStores() {}

    public static void register() {
        ResourceLoader.get(ResourceType.SERVER_DATA).registerReloader(MiddleEarth.id("structure_stores"), (SynchronousResourceReloader) StructureStores::load);
    }

    /** runs after each reload has swapped the overlays in, on the thread that applies the reload */
    public static void onReload(Runnable listener) {
        RELOADED.add(listener);
    }

    /** the guessed stores of a placed piece, in world positions, with its template's overlay applied */
    public static List<Store> merge(PoolStructurePiece piece, List<Store> inferred) {
        if (!(piece.getPoolElement() instanceof SinglePoolElement single) || single.location.left().isEmpty()) return inferred;
        return merge(single.location.left().get(), pos -> NestSurvey.placedAt(piece, pos), inferred);
    }

    /** the same for a template placed by toWorld, such as a room a settlement builds later; a doorway copy takes its source's overlay */
    public static List<Store> merge(Identifier template, UnaryOperator<BlockPos> toWorld, List<Store> inferred) {
        Map<Identifier, List<Entry>> loaded = overlays;
        List<Entry> entries = loaded.getOrDefault(template, loaded.get(DoorProfiles.base(template)));
        return entries == null ? inferred : merge(template, entries, toWorld, inferred, StructureStores::skipped);
    }

    /** the merge itself, with these entries in place of the loaded ones; skipped hears of each goods entry on no container */
    public static List<Store> merge(Identifier template, List<Entry> entries, UnaryOperator<BlockPos> toWorld, List<Store> inferred, Consumer<String> skipped) {
        Map<BlockPos, Store> byPos = new LinkedHashMap<>();
        for (Store store : inferred) byPos.put(store.pos(), store);
        for (Entry entry : entries) {
            BlockPos at = toWorld.apply(entry.pos());
            if (entry.remove()) {
                byPos.remove(at);
            } else if (entry.kind().orElseThrow().holdsGoods() && !byPos.containsKey(at)) {
                skipped.accept(template + " " + entry.pos());
            } else {
                byPos.put(at, entry.placed(toWorld));
            }
        }
        return List.copyOf(byPos.values());
    }

    private static void skipped(String store) {
        if (WARNED.add(store)) MiddleEarth.LOGGER.logWarn("The store of " + store + " is on no container; it is skipped");
    }

    private static void load(ResourceManager manager) {
        Map<Identifier, List<Entry>> loaded = new HashMap<>();
        for (Map.Entry<Identifier, Resource> file : manager.findResources(FOLDER, id -> id.getPath().endsWith(".json")).entrySet()) {
            Identifier path = file.getKey();
            Identifier template = Identifier.of(path.getNamespace(), path.getPath().substring(FOLDER.length() + 1, path.getPath().length() - ".json".length()));
            try (Reader reader = file.getValue().getReader()) {
                JsonElement json = JsonParser.parseReader(reader);
                Overlay.CODEC.parse(JsonOps.INSTANCE, json)
                        .ifSuccess(overlay -> loaded.put(template, List.copyOf(overlay.stores())))
                        .ifError(error -> MiddleEarth.LOGGER.logWarn("Store overlay " + path + " doesn't read: " + error.message()));
            } catch (IOException | JsonParseException exception) {
                MiddleEarth.LOGGER.logWarn("Couldn't read store overlay " + path + ": " + exception);
            }
        }
        overlays = Map.copyOf(loaded);
        WARNED.clear();
        RELOADED.forEach(Runnable::run);
    }
}
