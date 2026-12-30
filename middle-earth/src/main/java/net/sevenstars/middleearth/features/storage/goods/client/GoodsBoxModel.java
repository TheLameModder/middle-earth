package net.sevenstars.middleearth.features.storage.goods.client;

import net.fabricmc.fabric.api.client.model.loading.v1.wrapper.WrapperBlockStateModel;
import net.fabricmc.fabric.api.renderer.v1.mesh.QuadEmitter;
import net.minecraft.block.BlockState;
import net.minecraft.client.render.BlockRenderLayer;
import net.minecraft.client.render.model.BlockStateModel;
import net.minecraft.client.texture.Sprite;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.random.Random;
import net.minecraft.world.BlockRenderView;
import net.sevenstars.middleearth.features.storage.goods.GoodsBoxBlockEntity;
import org.jetbrains.annotations.Nullable;

import java.util.function.Predicate;

/**
 * A goods box's model: the box itself, then its goods built into the chunk mesh from the box's (item, step) render
 * data. The bed is a base in the goods' average colour under a layer of their icons at pile size; near full, the
 * items pile above it in a 2 x 2, then 3, then 1, each resting on the one below and a little lighter. Every item has a
 * thin side so a pile seen low down doesn't read as paper. Runs on chunk-builder threads: it reads only the render
 * data and the bake's sprite table and allocates nothing.
 */
final class GoodsBoxModel extends WrapperBlockStateModel {
    private static final float PX = 1F / 16F;
    // an item lies 6 px across and 0.4 px thick, a campfire item's size
    private static final float ITEM = 6F, THICK = 0.4F;
    // each layer of quads sits this far above the one under it
    private static final float LIFT = 0.02F;
    private static final float[] LAYER_SHADE = {0.74F, 0.88F, 1.0F};
    // the bed's base samples the sprite's flat lower half, away from its edges
    private static final float BASE_U0 = 0.25F, BASE_U1 = 0.75F, BASE_V0 = 0.6F, BASE_V1 = 0.9F;

    private final GoodsSprites sprites;
    private final GoodsLayout layout;

    GoodsBoxModel(BlockStateModel box, GoodsSprites sprites, GoodsLayout layout) {
        super(box);
        this.sprites = sprites;
        this.layout = layout;
    }

    @Override
    public void emitQuads(QuadEmitter emitter, BlockRenderView view, BlockPos pos, BlockState state, Random random,
                          Predicate<@Nullable Direction> cullTest) {
        wrapped.emitQuads(emitter, view, pos, state, random, cullTest);
        if (!(view.getBlockEntityRenderData(pos) instanceof GoodsBoxBlockEntity.Shown shown) || shown.step() <= 0) return;
        GoodsSprites.Goods goods = sprites.get(shown.item());
        float level = layout.level(shown.step());
        emitBed(emitter, goods.sprite(), level);
        float floor = level + 2 * LIFT;
        if (shown.step() < layout.firstPileStep) {
            if (shown.asItems()) emitItems(emitter, goods, layout.lying, Math.min(shown.step(), 4), floor, LAYER_SHADE[2]);
            return;
        }
        emitItems(emitter, goods, layout.pileLayer(0), 4, floor, LAYER_SHADE[0]);
        if (shown.step() > layout.firstPileStep) emitItems(emitter, goods, layout.pileLayer(1), 3, floor + THICK, LAYER_SHADE[1]);
        if (shown.step() >= layout.lastStep) emitItems(emitter, goods, layout.pileLayer(2), 1, floor + 2 * THICK, LAYER_SHADE[2]);
    }

    private void emitBed(QuadEmitter emitter, Sprite sprite, float level) {
        float x0 = layout.opening * PX, x1 = (layout.opening + layout.width) * PX, y = level * PX;
        int base = grey(layout.baseShade);
        emitter.pos(0, x0, y, x0).pos(1, x0, y, x1).pos(2, x1, y, x1).pos(3, x1, y, x0);
        emitter.uv(0, sprite.getFrameU(BASE_U0), sprite.getFrameV(BASE_V0)).uv(1, sprite.getFrameU(BASE_U0), sprite.getFrameV(BASE_V1))
            .uv(2, sprite.getFrameU(BASE_U1), sprite.getFrameV(BASE_V1)).uv(3, sprite.getFrameU(BASE_U1), sprite.getFrameV(BASE_V0));
        emitter.color(base, base, base, base).nominalFace(Direction.UP).cullFace(null).emit();
        float[] bed = layout.bed;
        int shade = grey(layout.bedShade);
        for (int i = 0; i < bed.length; i += 3) {
            emitTop(emitter, sprite, bed[i], bed[i + 1], level + LIFT, (int) bed[i + 2], shade);
        }
    }

    private void emitItems(QuadEmitter emitter, GoodsSprites.Goods goods, float[] slots, int count, float y, float shade) {
        int colour = grey(shade);
        for (int i = 0; i < count && 3 * i < slots.length; i++) {
            float cx = slots[3 * i], cz = slots[3 * i + 1];
            int turn = (int) slots[3 * i + 2];
            emitTop(emitter, goods.sprite(), cx, cz, y + THICK, turn, colour);
            emitSides(emitter, goods, cx, cz, y, turn, colour);
        }
    }

    // an item's upper face, its icon turned by quarter turns about (cx, cz)
    private static void emitTop(QuadEmitter emitter, Sprite sprite, float cx, float cz, float y, int turn, int colour) {
        float h = ITEM / 2, wy = y * PX;
        corner(emitter, 0, sprite, cx, cz, wy, turn, -h, -h, 0, 0);
        corner(emitter, 1, sprite, cx, cz, wy, turn, -h, h, 0, 1);
        corner(emitter, 2, sprite, cx, cz, wy, turn, h, h, 1, 1);
        corner(emitter, 3, sprite, cx, cz, wy, turn, h, -h, 1, 0);
        emitter.color(colour, colour, colour, colour).nominalFace(Direction.UP).cullFace(null)
            .renderLayer(BlockRenderLayer.CUTOUT).emit();
    }

    private static void corner(QuadEmitter emitter, int vertex, Sprite sprite, float cx, float cz, float wy, int turn,
                               float a, float b, float u, float v) {
        emitter.pos(vertex, (cx + turnX(turn, a, b)) * PX, wy, (cz + turnZ(turn, a, b)) * PX);
        emitter.uv(vertex, sprite.getFrameU(u), sprite.getFrameV(v * 0.5F));
    }

    // The item's sides: one quad per edge run, sampling the run's own pixels across the item's thickness. Vertices go
    // round counter-clockwise seen from outside: the run's left end (seen from outside) first, top then bottom.
    private static void emitSides(QuadEmitter emitter, GoodsSprites.Goods goods, float cx, float cz, float y, int turn, int colour) {
        float[] runs = goods.edges();
        Sprite sprite = goods.sprite();
        float scale = ITEM / GoodsIcons.SIZE, half = ITEM / 2, top = (y + THICK) * PX, bottom = y * PX;
        for (int i = 0; i < runs.length; i += GoodsSprites.EDGE_FLOATS) {
            boolean alongX = runs[i] == 0;
            float line = runs[i + 1], start = runs[i + 2], end = runs[i + 3], pixel = runs[i + 4], side = runs[i + 5];
            // the run's ends and outward side in the item's own pixels, then turned into the box
            float ax = alongX ? start : line, ay = alongX ? line : start, bx = alongX ? end : line, by = alongX ? line : end;
            float nx = alongX ? 0 : side, ny = alongX ? side : 0;
            float ox = turnX(turn, nx, ny), oz = turnZ(turn, nx, ny);
            float pax = cx + turnX(turn, ax * scale - half, ay * scale - half), paz = cz + turnZ(turn, ax * scale - half, ay * scale - half);
            float pbx = cx + turnX(turn, bx * scale - half, by * scale - half), pbz = cz + turnZ(turn, bx * scale - half, by * scale - half);
            // the left end is the one further along the outward side turned a quarter clockwise
            boolean aLeft = pax * oz - paz * ox <= pbx * oz - pbz * ox;
            float lx = aLeft ? pax : pbx, lz = aLeft ? paz : pbz, rx = aLeft ? pbx : pax, rz = aLeft ? pbz : paz;
            float la = aLeft ? start : end, ra = aLeft ? end : start;
            emitter.pos(0, lx * PX, top, lz * PX).pos(1, lx * PX, bottom, lz * PX).pos(2, rx * PX, bottom, rz * PX).pos(3, rx * PX, top, rz * PX);
            sideUv(emitter, 0, sprite, alongX, la, pixel);
            sideUv(emitter, 1, sprite, alongX, la, pixel + 1);
            sideUv(emitter, 2, sprite, alongX, ra, pixel + 1);
            sideUv(emitter, 3, sprite, alongX, ra, pixel);
            emitter.color(colour, colour, colour, colour).nominalFace(Direction.getFacing(ox, 0, oz)).cullFace(null)
                .renderLayer(BlockRenderLayer.CUTOUT).emit();
        }
    }

    // along the run the texture follows the run's pixels; across the item's thickness it spans that one pixel
    private static void sideUv(QuadEmitter emitter, int vertex, Sprite sprite, boolean alongX, float along, float across) {
        float u = (alongX ? along : across) / GoodsIcons.SIZE, v = (alongX ? across : along) / GoodsIcons.SIZE;
        emitter.uv(vertex, sprite.getFrameU(u), sprite.getFrameV(v * 0.5F));
    }

    private static float turnX(int turn, float a, float b) {
        return switch (turn & 3) {
            case 1 -> -b;
            case 2 -> -a;
            case 3 -> b;
            default -> a;
        };
    }

    private static float turnZ(int turn, float a, float b) {
        return switch (turn & 3) {
            case 1 -> a;
            case 2 -> -b;
            case 3 -> -a;
            default -> b;
        };
    }

    private static int grey(float shade) {
        int g = Math.max(0, Math.min(255, Math.round(255 * shade)));
        return 0xFF000000 | g << 16 | g << 8 | g;
    }
}
