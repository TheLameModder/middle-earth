package net.sevenstars.middleearth.features.storage.goods.client;

import it.unimi.dsi.fastutil.floats.FloatArrayList;
import net.minecraft.client.render.model.Baker;
import net.minecraft.client.render.model.SimpleModel;
import net.minecraft.client.texture.Sprite;
import net.minecraft.client.texture.SpriteAtlasTexture;
import net.minecraft.client.texture.SpriteContents;
import net.minecraft.client.util.SpriteIdentifier;
import net.minecraft.item.Item;
import net.minecraft.registry.Registries;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The goods sprites the atlas source made, with the runs of each silhouette's edge, looked up once per model bake and
 * read-only after, so a goods box finds its goods with one map lookup while the chunk is meshed. Only the sprites the
 * source made are looked up; any other item draws the neutral lumps.
 */
final class GoodsSprites {
    /** The per-bake cache key: the bake builds the table once and every goods box model shares it. */
    static final Baker.ResolvableCacheKey<GoodsSprites> KEY = GoodsSprites::build;
    private static final SimpleModel NAME = () -> MiddleEarth.MOD_ID + ":goods_box";
    // per run: the axis (0 along x, 1 along y), the boundary line, the run's start and end, the pixel row or column
    // the run belongs to, and the outward side (+1 or -1)
    static final int EDGE_FLOATS = 6;

    /** A sprite and its edge runs, in icon pixels. */
    record Goods(Sprite sprite, float[] edges) {
    }

    private final Map<Item, Goods> byItem;
    private final Goods neutral;

    private GoodsSprites(Map<Item, Goods> byItem, Goods neutral) {
        this.byItem = byItem;
        this.neutral = neutral;
    }

    Goods get(Item item) {
        Goods goods = byItem.get(item);
        return goods != null ? goods : neutral;
    }

    private static GoodsSprites build(Baker baker) {
        Goods neutral = goods(sprite(baker, StoredGoodsAtlasSource.NEUTRAL));
        Map<Item, Goods> byItem = new IdentityHashMap<>();
        for (Identifier id : StoredGoodsAtlasSource.made()) {
            Optional<Item> item = Registries.ITEM.getOptionalValue(id);
            item.ifPresent(found -> byItem.put(found, goods(sprite(baker, StoredGoodsAtlasSource.spriteId(id)))));
        }
        MiddleEarth.LOGGER.logDebugMsg("Goods box sprites: " + byItem.size() + " items");
        return new GoodsSprites(byItem, neutral);
    }

    private static Sprite sprite(Baker baker, Identifier id) {
        return baker.getSpriteGetter().get(new SpriteIdentifier(SpriteAtlasTexture.BLOCK_ATLAS_TEXTURE, id), NAME);
    }

    private static Goods goods(Sprite sprite) {
        return new Goods(sprite, edges(sprite.getContents()));
    }

    // Runs of silhouette edge: for each row, the stretches where an opaque pixel has a clear (or no) pixel above it,
    // and below it; then the same down each column. Merged runs keep a box's pile to a few dozen side quads.
    static float[] edges(SpriteContents contents) {
        FloatArrayList runs = new FloatArrayList();
        for (int axis = 0; axis < 2; axis++) {
            for (int line = 0; line < GoodsIcons.SIZE; line++) {
                for (int side = -1; side <= 1; side += 2) {
                    addRuns(contents, runs, axis, line, side);
                }
            }
        }
        return runs.toFloatArray();
    }

    private static void addRuns(SpriteContents contents, FloatArrayList runs, int axis, int line, int side) {
        int start = -1;
        for (int i = 0; i <= GoodsIcons.SIZE; i++) {
            boolean edge = i < GoodsIcons.SIZE && opaque(contents, axis, line, i) && !opaque(contents, axis, line + side, i);
            if (edge && start < 0) start = i;
            if (!edge && start >= 0) {
                float boundary = side > 0 ? line + 1 : line;
                runs.add(axis);
                runs.add(boundary);
                runs.add(start);
                runs.add(i);
                runs.add(line);
                runs.add(side);
                start = -1;
            }
        }
    }

    // axis 0: line is the row (y) and i the column (x); axis 1 the other way round
    private static boolean opaque(SpriteContents contents, int axis, int line, int i) {
        if (line < 0 || line >= GoodsIcons.SIZE) return false;
        int x = axis == 0 ? i : line, y = axis == 0 ? line : i;
        return !contents.isPixelTransparent(0, x, y);
    }
}
