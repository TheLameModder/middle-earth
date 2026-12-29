package net.sevenstars.middleearth.features.boardgames.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.block.BlockRenderManager;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.render.block.entity.state.BlockEntityRenderState;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.sevenstars.middleearth.features.boardgames.BoardGames;
import net.sevenstars.middleearth.features.boardgames.block.BoardGameBlock;
import net.sevenstars.middleearth.features.boardgames.block.BoardGameBlockEntity;
import net.sevenstars.middleearth.features.boardgames.block.BoardKind;
import net.sevenstars.middleearth.features.boardgames.block.BoardPieceBlock;
import net.sevenstars.middleearth.features.boardgames.block.BoardPieceBlock.Piece;
import net.sevenstars.middleearth.features.boardgames.rules.CellGame;
import net.sevenstars.middleearth.features.boardgames.rules.HuntGame;
import net.sevenstars.middleearth.features.boardgames.rules.MerelsGame;
import net.sevenstars.middleearth.features.boardgames.rules.SoldiersGame;
import net.sevenstars.middleearth.features.boardgames.rules.SowingGame;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;

import java.util.Arrays;
import java.util.function.IntFunction;
import java.util.function.Supplier;

/**
 * Draws the pieces on a cell board, plus three kinds of cell marker: an outline under the crosshair, a gold mark on the
 * piece that is picked up, and green marks on every legal target. All positions are in board pixels (see
 * {@link BoardKind}) and are turned into the board's own frame once per frame. The render state keeps its piece and
 * mark slots between frames, so a board in view allocates nothing once its slots have grown to fit.
 */
@Environment(EnvType.CLIENT)
public class BoardGameRenderer implements BlockEntityRenderer<BoardGameBlockEntity, BoardGameRenderer.State> {
    private static final float LIFT = 1.5f;
    private static final float[] HOVER = {1, 1, 1}, SELECTED = {1, 0.82f, 0.3f}, TARGET = {0.45f, 1, 0.45f};
    /** Counters drawn in a pit before they start to stack, as a 2 × 3 grid of offsets in pixels. */
    private static final double[][] PIT_SPOTS = {{-1, -1.6}, {1, -1.6}, {-1, 0}, {1, 0}, {-1, 1.6}, {1, 1.6}};
    private static final int PIT_DRAWN = 18, STORE_DRAWN = 36;
    private static final Piece[] COUNTERS = {Piece.COUNTER_GARNET, Piece.COUNTER_BERYL, Piece.COUNTER_IRON, Piece.COUNTER_GOLD};
    /** First size of a state's piece and mark slots; they double from there when a board needs more. */
    private static final int GROWN_SLOTS = 32;

    private final BlockRenderManager blocks;
    /** Reused for each turn: render submission runs on the render thread only. */
    private final Quaternionf turn = new Quaternionf();
    /** Reused for the hovered board's origin; render state updates run on the render thread only. */
    private static final BlockPos.Mutable HOVER_ORIGIN = new BlockPos.Mutable();

    public BoardGameRenderer(BlockEntityRendererFactory.Context context) {
        this.blocks = context.renderManager();
    }

    public static class State extends BlockEntityRenderState {
        BoardKind kind = BoardKind.HUNT;
        Direction facing = Direction.SOUTH;
        Placed[] pieces = new Placed[0];
        int pieceCount;
        Mark[] marks = new Mark[0];
        int markCount;

        void place(Piece piece, double u, double v, double y, float turn) {
            if (pieceCount == pieces.length) {
                pieces = grow(pieces, Placed::new, Placed[]::new);
            }
            Placed p = pieces[pieceCount++];
            p.piece = piece;
            p.u = u;
            p.v = v;
            p.y = y;
            p.turn = turn;
        }

        void mark(double u, double v, double w, double d, float[] colour) {
            if (markCount == marks.length) {
                marks = grow(marks, Mark::new, Mark[]::new);
            }
            Mark m = marks[markCount++];
            m.u = u;
            m.v = v;
            m.w = w;
            m.d = d;
            m.colour = colour;
        }

        private static <T> T[] grow(T[] slots, Supplier<T> fresh, IntFunction<T[]> array) {
            T[] bigger = Arrays.copyOf(slots, Math.max(GROWN_SLOTS, slots.length * 2));
            for (int i = slots.length; i < bigger.length; i++) {
                bigger[i] = fresh.get();
            }
            return bigger;
        }
    }

    /** A piece model at a board position (pixels), {@code y} above the board surface. */
    static final class Placed {
        Piece piece;
        double u, v, y;
        float turn;
    }

    /** A highlight over a cell, {@code w} by {@code d} pixels. */
    static final class Mark {
        double u, v, w, d;
        float[] colour;
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void updateRenderState(BoardGameBlockEntity board, State state, float tickProgress, Vec3d cameraPos,
                                  ModelCommandRenderer.CrumblingOverlayCommand crumblingOverlay) {
        BlockEntityRenderer.super.updateRenderState(board, state, tickProgress, cameraPos, crumblingOverlay);
        state.kind = board.kind();
        state.facing = board.facing();
        state.pieceCount = 0;
        state.markCount = 0;
        CellGame game = board.game();
        if (state.kind == BoardKind.SOWING) {
            sowing(state, (SowingGame) game, board.getPos());
        } else {
            for (int cell = 0; cell < game.cells(); cell++) {
                Piece piece = piece(state.kind, game.pieceAt(cell));
                if (piece == null) continue;
                state.place(piece, state.kind.centreU(cell), state.kind.centreV(cell),
                    cell == game.selected() ? LIFT : 0, turn(board.getPos(), cell));
            }
        }
        if (!game.over()) {
            boolean showTargets = game.selected() != CellGame.NONE
                || (game instanceof MerelsGame merels && merels.removing());
            for (int cell = 0; showTargets && cell < game.cells(); cell++) {
                if (game.isTarget(cell)) mark(state, cell, TARGET);
            }
            if (game.selected() != CellGame.NONE) mark(state, game.selected(), SELECTED);
        }
        int hover = hoveredCell(board);
        if (hover != CellGame.NONE) mark(state, hover, HOVER);
    }

    private static void mark(State state, int cell, float[] colour) {
        BoardKind kind = state.kind;
        state.mark(kind.centreU(cell), kind.centreV(cell), kind.cellWidth(), kind.cellDepth(), colour);
    }

    /** The cell under the local player's crosshair, if it rests on this board. */
    static int hoveredCell(BoardGameBlockEntity board) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (!(client.crosshairTarget instanceof BlockHitResult hit) || client.world == null) return CellGame.NONE;
        BlockState hitState = client.world.getBlockState(hit.getBlockPos());
        if (!(hitState.getBlock() instanceof BoardGameBlock)) return CellGame.NONE;
        if (!BoardGameBlock.originOf(hitState, hit.getBlockPos(), HOVER_ORIGIN).equals(board.getPos())) return CellGame.NONE;
        return board.cellAt(hit.getPos());
    }

    private static @Nullable Piece piece(BoardKind kind, int code) {
        return switch (kind) {
            case HUNT -> switch (code) {
                case HuntGame.ATTACKER -> Piece.HUNT_ATTACKER;
                case HuntGame.DEFENDER -> Piece.HUNT_DEFENDER;
                case HuntGame.KING -> Piece.HUNT_KING;
                default -> null;
            };
            case SOLDIERS -> switch (code) {
                case SoldiersGame.LIGHT_SOLDIER -> Piece.SOLDIER_LIGHT;
                case SoldiersGame.LIGHT_LEADER -> Piece.LEADER_LIGHT;
                case SoldiersGame.DARK_SOLDIER -> Piece.SOLDIER_DARK;
                case SoldiersGame.DARK_LEADER -> Piece.LEADER_DARK;
                default -> null;
            };
            case MERELS -> code == 1 ? Piece.MEREL_LIGHT : code == 2 ? Piece.MEREL_DARK : null;
            case SOWING -> null;
        };
    }

    /** A small fixed twist per piece so a row of men doesn't look stamped out. */
    private static float turn(BlockPos pos, int cell) {
        long h = pos.asLong() * 31 + cell * 0x9E3779B97F4A7C15L;
        return (float) ((h >>> 40) % 25) - 12;
    }

    private static void sowing(State state, SowingGame game, BlockPos pos) {
        for (int pit = 0; pit < SowingGame.PITS; pit++) {
            double u = state.kind.centreU(pit), v = state.kind.centreV(pit);
            int n = Math.min(game.pieceAt(pit), PIT_DRAWN);
            for (int i = 0; i < n; i++) {
                double[] spot = PIT_SPOTS[i % PIT_SPOTS.length];
                double layer = i / PIT_SPOTS.length;
                double jx = layer * 0.5 * ((i & 1) == 0 ? 1 : -1);
                state.place(counter(pos, pit, i), u + spot[0] + jx, v + spot[1] - layer * 0.4,
                    -1.5 + layer, turn(pos, pit * 64 + i));
            }
        }
        for (int seat = 0; seat < 2; seat++) {
            double u = BoardKind.storeU(seat), v = BoardKind.storeV(seat);
            int n = Math.min(game.store(seat), STORE_DRAWN);
            for (int i = 0; i < n; i++) {
                int col = i % 2, row = (i / 2) % 6, layer = i / 12;
                state.place(counter(pos, 20 + seat, i), u - 0.8 + col * 1.6 + layer * 0.3,
                    v - 4.5 + row * 1.8, -1.5 + layer, turn(pos, 2000 + seat * 64 + i));
            }
        }
    }

    private static Piece counter(BlockPos pos, int pit, int i) {
        long h = (pos.asLong() ^ (pit * 0x632BE59BD9B4E019L)) + i * 0x9E3779B97F4A7C15L;
        h ^= h >>> 29;
        return COUNTERS[(int) Math.floorMod(h, (long) COUNTERS.length)];
    }

    @Override
    public void render(State state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState cameraState) {
        int light = state.lightmapCoordinates;
        int overlay = OverlayTexture.DEFAULT_UV;
        BlockState base = BoardGames.BOARD_GAME_PIECE.getDefaultState();
        double surface = state.kind.height / 16.0;
        matrices.push();
        matrices.translate(0.5, 0, 0.5);
        matrices.multiply(turn.rotationY(-state.facing.getPositiveHorizontalDegrees() * MathHelper.RADIANS_PER_DEGREE));
        for (int i = 0; i < state.pieceCount; i++) {
            Placed p = state.pieces[i];
            matrices.push();
            matrices.translate(p.u / 16 - 0.5, surface + p.y / 16, 0.5 - p.v / 16);
            matrices.multiply(turn.rotationY(p.turn * MathHelper.RADIANS_PER_DEGREE));
            matrices.translate(-0.5, 0, -0.5);
            queue.submitBlockStateModel(matrices, RenderLayers.cutout(),
                blocks.getModel(base.with(BoardPieceBlock.PIECE, p.piece)), 1, 1, 1, light, overlay, 0);
            matrices.pop();
        }
        BlockState marker = base.with(BoardPieceBlock.PIECE, Piece.MARKER);
        for (int i = 0; i < state.markCount; i++) {
            Mark m = state.marks[i];
            matrices.push();
            matrices.translate(m.u / 16 - 0.5, surface + 0.004, 0.5 - m.v / 16);
            matrices.scale((float) (m.w / 16), 1, (float) (m.d / 16));
            matrices.translate(-0.5, 0, -0.5);
            queue.submitBlockStateModel(matrices, TexturedRenderLayers.getBlockTranslucentCull(), blocks.getModel(marker),
                m.colour[0], m.colour[1], m.colour[2], light, overlay, 0);
            matrices.pop();
        }
        matrices.pop();
    }

    @Override
    public boolean rendersOutsideBoundingBox() {
        return true;
    }
}
