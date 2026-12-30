package net.sevenstars.middleearth.features.storage.goods.client;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.MapCodec;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.client.texture.SpriteDimensions;
import net.minecraft.client.texture.atlas.AtlasSource;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.resource.Resource;
import net.minecraft.resource.ResourceManager;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.storage.goods.GoodsSpriteList;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.io.Reader;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * A block-atlas source that gives the goods a box can hold their goods sprites, built from each item's own icon
 * every time resources load, so resource packs carry through. For the namespaces the goods-sprite list speaks for,
 * only the items on that list get a sprite; for any other mod's items, only those drawn as a flat icon do, and the
 * rest fall back to the neutral lumps. The item's model definition is followed to its model and up the parent chain:
 * a chain ending in a flat item model gives its first layer as the icon, and any other (an item drawn as a block, or a
 * broken model) gives plain lumps in the colour of its model's first texture.
 * The sprite loader runs this on its worker threads; it reads only the resource manager it is handed and the frozen
 * item registry, so no file or registry work happens on the render thread. The ids it made sprites for are published
 * whole when it finishes, for the model bake of the same reload to look up.
 */
public record StoredGoodsAtlasSource() implements AtlasSource {
    public static final MapCodec<StoredGoodsAtlasSource> CODEC = MapCodec.unit(StoredGoodsAtlasSource::new);
    public static final Identifier NEUTRAL = MiddleEarth.id("goods/neutral");
    // parent chains are a handful deep; this only stops a loop
    private static final int MAX_PARENTS = 16, MAX_REFERENCES = 8;
    // replaced whole at each block-atlas load, which always comes before that reload's model bake
    private static volatile Set<Identifier> made = Set.of();

    /** The goods sprite's name for an item. */
    public static Identifier spriteId(Identifier item) {
        return MiddleEarth.id("goods/" + item.getNamespace() + "/" + item.getPath());
    }

    /** The item ids the last block-atlas load made goods sprites for. */
    static Set<Identifier> made() {
        return made;
    }

    @Override
    public void load(ResourceManager resources, SpriteRegions regions) {
        regions.add(NEUTRAL, opener -> contents(NEUTRAL, GoodsIcons.lumps(GoodsIcons.NEUTRAL)));
        Listed listed = readList(resources);
        Set<Identifier> added = new HashSet<>();
        for (Item item : Registries.ITEM) {
            if (item.getMaxCount() <= 1) continue;
            Identifier id = Registries.ITEM.getId(item);
            Identifier sprite = spriteId(id);
            if (listed.covers(id)) {
                if (!listed.items().contains(id)) continue;
                regions.add(sprite, opener -> contents(sprite, build(resources, id)));
            } else {
                int[] icon = flatIcon(resources, id);
                if (icon == null) continue;
                regions.add(sprite, opener -> contents(sprite, GoodsIcons.fromIcon(icon)));
            }
            added.add(id);
        }
        made = Set.copyOf(added);
    }

    /** The goods list: the namespaces it speaks for, and the items in them that a goods box can hold. */
    record Listed(Set<String> namespaces, Set<Identifier> items) {
        boolean covers(Identifier item) {
            return namespaces.contains(item.getNamespace());
        }
    }

    // every pack's copy is merged, so a resource pack or another mod can add to the list
    static Listed readList(ResourceManager resources) {
        Set<String> namespaces = new HashSet<>();
        Set<Identifier> items = new HashSet<>();
        for (Resource resource : resources.getAllResources(GoodsSpriteList.FILE)) {
            try (Reader reader = resource.getReader()) {
                GoodsSpriteList list = GoodsSpriteList.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseReader(reader))
                    .getOrThrow(JsonParseException::new);
                namespaces.addAll(list.namespaces());
                items.addAll(list.items());
            } catch (IOException | JsonParseException e) {
                MiddleEarth.LOGGER.logWarn("Skipped a goods list in " + resource.getPackId() + ": " + e.getMessage());
            }
        }
        return new Listed(Set.copyOf(namespaces), Set.copyOf(items));
    }

    // another mod's item: its flat icon, or null when it is drawn as a block or its model cannot be read
    private static int @Nullable [] flatIcon(ResourceManager resources, Identifier item) {
        try {
            Found found = find(resources, item);
            return found.icon() == null ? null : readSquare(resources, found.icon());
        } catch (IOException | JsonParseException | IllegalStateException | UnsupportedOperationException e) {
            MiddleEarth.LOGGER.logDebugMsg("No goods sprite for " + item + ", its model could not be read: "
                + e.getMessage());
            return null;
        }
    }

    @Override
    public MapCodec<? extends AtlasSource> getCodec() {
        return CODEC;
    }

    private static SpriteContents contents(Identifier id, int[] argb) {
        NativeImage image = new NativeImage(GoodsIcons.SIZE, GoodsIcons.HEIGHT, false);
        for (int y = 0; y < GoodsIcons.HEIGHT; y++) {
            for (int x = 0; x < GoodsIcons.SIZE; x++) {
                image.setColorArgb(x, y, argb[y * GoodsIcons.SIZE + x]);
            }
        }
        return new SpriteContents(id, new SpriteDimensions(GoodsIcons.SIZE, GoodsIcons.HEIGHT), image);
    }

    static int[] build(ResourceManager resources, Identifier item) {
        try {
            Found found = find(resources, item);
            int[] icon = found.icon() == null ? null : readSquare(resources, found.icon());
            if (icon != null) return GoodsIcons.fromIcon(icon);
            int[] texture = found.firstTexture() == null ? null : readSquare(resources, found.firstTexture());
            if (texture != null) return GoodsIcons.lumps(GoodsIcons.average(texture));
        } catch (IOException | JsonParseException | IllegalStateException | UnsupportedOperationException e) {
            MiddleEarth.LOGGER.logDebugMsg("Plain goods sprite for " + item + ", its model could not be read: " + e.getMessage());
        }
        return GoodsIcons.lumps(GoodsIcons.NEUTRAL);
    }

    /** The flat icon, or else the first texture the model names; either may be null. */
    private record Found(@Nullable Identifier icon, @Nullable Identifier firstTexture) {
    }

    private static Found find(ResourceManager resources, Identifier item) throws IOException {
        JsonObject definition = readJson(resources, item.withPath(path -> "items/" + path + ".json"));
        Identifier model = definition == null ? null : firstModel(definition);
        Map<String, String> textures = new LinkedHashMap<>();
        for (int depth = 0; model != null && depth < MAX_PARENTS; depth++) {
            if (isFlatItemModel(model)) return new Found(texture(textures, "layer0"), null);
            JsonObject json = readJson(resources, model.withPath(path -> "models/" + path + ".json"));
            if (json == null) break;
            if (json.has("textures")) {
                for (Map.Entry<String, JsonElement> entry : json.getAsJsonObject("textures").entrySet()) {
                    textures.putIfAbsent(entry.getKey(), entry.getValue().getAsString());
                }
            }
            model = json.has("parent") ? Identifier.tryParse(json.get("parent").getAsString()) : null;
        }
        for (String key : textures.keySet()) {
            Identifier first = texture(textures, key);
            if (first != null) return new Found(null, first);
        }
        return new Found(null, null);
    }

    private static boolean isFlatItemModel(Identifier model) {
        return model.getNamespace().equals(Identifier.DEFAULT_NAMESPACE)
            && (model.getPath().equals("item/generated") || model.getPath().startsWith("item/handheld"));
    }

    // a texture slot's value, following "#other" references to the slot they name
    private static @Nullable Identifier texture(Map<String, String> textures, String key) {
        String value = textures.get(key);
        for (int hops = 0; value != null && value.startsWith("#") && hops < MAX_REFERENCES; hops++) {
            value = textures.get(value.substring(1));
        }
        return value == null || value.startsWith("#") ? null : Identifier.tryParse(value);
    }

    // the first plain model an item definition names, looking through its selections and fallbacks in order
    private static @Nullable Identifier firstModel(JsonElement element) {
        if (element.isJsonArray()) {
            for (JsonElement child : element.getAsJsonArray()) {
                Identifier found = firstModel(child);
                if (found != null) return found;
            }
            return null;
        }
        if (!element.isJsonObject()) return null;
        JsonObject object = element.getAsJsonObject();
        JsonElement type = object.get("type"), model = object.get("model");
        if (type != null && type.isJsonPrimitive() && type.getAsString().endsWith("model")
            && model != null && model.isJsonPrimitive()) {
            return Identifier.tryParse(model.getAsString());
        }
        for (Map.Entry<String, JsonElement> entry : object.entrySet()) {
            Identifier found = firstModel(entry.getValue());
            if (found != null) return found;
        }
        return null;
    }

    private static @Nullable JsonObject readJson(ResourceManager resources, Identifier path) throws IOException {
        Optional<Resource> resource = resources.getResource(path);
        if (resource.isEmpty()) return null;
        try (Reader reader = resource.get().getReader()) {
            JsonElement json = JsonParser.parseReader(reader);
            return json.isJsonObject() ? json.getAsJsonObject() : null;
        }
    }

    // the texture's first square frame, sampled to SIZE x SIZE, or null when it is missing or not at least square
    private static int @Nullable [] readSquare(ResourceManager resources, Identifier texture) throws IOException {
        Optional<Resource> resource = resources.getResource(texture.withPath(path -> "textures/" + path + ".png"));
        if (resource.isEmpty()) return null;
        try (InputStream in = resource.get().getInputStream(); NativeImage image = NativeImage.read(in)) {
            int width = image.getWidth();
            if (width <= 0 || image.getHeight() < width) return null;
            int[] pixels = new int[GoodsIcons.SIZE * GoodsIcons.SIZE];
            for (int y = 0; y < GoodsIcons.SIZE; y++) {
                for (int x = 0; x < GoodsIcons.SIZE; x++) {
                    pixels[y * GoodsIcons.SIZE + x] = image.getColorArgb(x * width / GoodsIcons.SIZE, y * width / GoodsIcons.SIZE);
                }
            }
            return pixels;
        }
    }
}
