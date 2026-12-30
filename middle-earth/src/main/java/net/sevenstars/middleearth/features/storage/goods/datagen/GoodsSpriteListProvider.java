package net.sevenstars.middleearth.features.storage.goods.datagen;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.datagen.v1.FabricDataOutput;
import net.fabricmc.loader.api.FabricLoader;
import net.fabricmc.loader.api.ModContainer;
import net.minecraft.data.DataOutput;
import net.minecraft.data.DataProvider;
import net.minecraft.data.DataWriter;
import net.minecraft.data.tag.TagProvider;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.tag.TagBuilder;
import net.minecraft.registry.tag.TagEntry;
import net.minecraft.registry.tag.TagKey;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.storage.goods.GoodsSpriteList;
import net.sevenstars.middleearth.features.storage.goods.GoodsTags;

import java.io.IOException;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Stream;

/**
 * Writes the goods-sprite list from the crate tag (which takes in the basket's), so the client's atlas makes sprites
 * for exactly the goods a box can hold and no second list is kept by hand. The tag is resolved here from this run's
 * own item tag builders and the tag files every loaded mod ships; this mod's shipped files count only for tags the
 * builders don't make, so an earlier run's output never stands in for this one. Every file adds to its tag: no shipped
 * tag that this resolves uses replace.
 */
public class GoodsSpriteListProvider implements DataProvider {
    private static final Identifier OUTPUT = MiddleEarth.id("sprites");
    private final DataOutput.PathResolver path;
    private final String modId;
    private final CompletableFuture<TagProvider.TagLookup<Item>> itemTags;

    public GoodsSpriteListProvider(FabricDataOutput output, CompletableFuture<TagProvider.TagLookup<Item>> itemTags) {
        this.path = output.getResolver(DataOutput.OutputType.RESOURCE_PACK, "goods");
        this.modId = output.getModId();
        this.itemTags = itemTags;
    }

    @Override
    public CompletableFuture<?> run(DataWriter writer) {
        return itemTags.thenCompose(lookup -> {
            GoodsSpriteList list = new GoodsSpriteList(GoodsSpriteList.NAMESPACES, storable(lookup));
            return DataProvider.writeCodecToPath(writer, GoodsSpriteList.CODEC, list, path.resolveJson(OUTPUT));
        });
    }

    @Override
    public String getName() {
        return "Goods sprite list";
    }

    private List<Identifier> storable(TagProvider.TagLookup<Item> lookup) {
        Map<Identifier, List<JsonElement>> shipped = shippedEntries(lookup);
        Set<Identifier> items = new TreeSet<>();
        collect(GoodsTags.CRATE_STORABLE.id(), lookup, shipped, new HashSet<>(), items);
        items.removeIf(id -> !GoodsSpriteList.NAMESPACES.contains(id.getNamespace()));
        return List.copyOf(items);
    }

    // a tag's items, following its tag references; a cycle or a repeat is visited once
    private static void collect(Identifier tag, TagProvider.TagLookup<Item> lookup,
                                Map<Identifier, List<JsonElement>> shipped, Set<Identifier> seen, Set<Identifier> items) {
        if (!seen.add(tag)) return;
        List<JsonElement> entries = new ArrayList<>(shipped.getOrDefault(tag, List.of()));
        Optional<TagBuilder> built = lookup.apply(TagKey.of(RegistryKeys.ITEM, tag));
        if (built.isPresent()) {
            for (TagEntry entry : built.get().build()) {
                entries.add(TagEntry.CODEC.encodeStart(JsonOps.INSTANCE, entry).getOrThrow());
            }
        }
        for (JsonElement entry : entries) {
            String ref = entry.isJsonObject() ? entry.getAsJsonObject().get("id").getAsString() : entry.getAsString();
            if (ref.startsWith("#")) {
                collect(Identifier.of(ref.substring(1)), lookup, shipped, seen, items);
            } else if (Registries.ITEM.containsId(Identifier.of(ref))) {
                items.add(Identifier.of(ref));
            }
        }
    }

    // every loaded mod's shipped item tag files, by tag id
    private Map<Identifier, List<JsonElement>> shippedEntries(TagProvider.TagLookup<Item> lookup) {
        Map<Identifier, List<JsonElement>> entries = new HashMap<>();
        for (ModContainer mod : FabricLoader.getInstance().getAllMods()) {
            boolean own = mod.getMetadata().getId().equals(modId);
            for (Path root : mod.getRootPaths()) {
                for (Path namespace : list(root.resolve("data"))) {
                    readTags(namespace, own, lookup, entries);
                }
            }
        }
        return entries;
    }

    private static void readTags(Path namespace, boolean own, TagProvider.TagLookup<Item> lookup,
                                 Map<Identifier, List<JsonElement>> entries) {
        Path dir = namespace.resolve("tags").resolve("item");
        if (!Files.isDirectory(dir)) return;
        String ns = namespace.getFileName().toString().replace("/", "");
        try (Stream<Path> files = Files.walk(dir)) {
            for (Path file : files.filter(f -> f.toString().endsWith(".json")).toList()) {
                Identifier tag = Identifier.of(ns, tagPath(dir, file));
                if (own && lookup.apply(TagKey.of(RegistryKeys.ITEM, tag)).isPresent()) continue;
                entries.computeIfAbsent(tag, id -> new ArrayList<>()).addAll(values(file));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("Couldn't read the item tags in " + dir, e);
        }
    }

    // the tag's path from its file, joined with slashes whatever the file system's separator
    private static String tagPath(Path dir, Path file) {
        Path relative = dir.relativize(file);
        StringBuilder path = new StringBuilder();
        for (Path part : relative) {
            if (!path.isEmpty()) path.append('/');
            path.append(part.toString().replace("/", ""));
        }
        return path.substring(0, path.length() - ".json".length());
    }

    private static List<JsonElement> values(Path file) throws IOException {
        try (Reader reader = Files.newBufferedReader(file)) {
            JsonObject json = JsonParser.parseReader(reader).getAsJsonObject();
            List<JsonElement> values = new ArrayList<>();
            if (json.has("values")) json.getAsJsonArray("values").forEach(values::add);
            return values;
        }
    }

    private static List<Path> list(Path dir) {
        if (!Files.isDirectory(dir)) return List.of();
        try (Stream<Path> children = Files.list(dir)) {
            return children.filter(Files::isDirectory).toList();
        } catch (IOException e) {
            throw new UncheckedIOException("Couldn't list " + dir, e);
        }
    }
}
