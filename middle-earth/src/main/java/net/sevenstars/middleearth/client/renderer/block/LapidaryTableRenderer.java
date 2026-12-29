package net.sevenstars.middleearth.client.renderer.block;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.RenderLayers;
import net.minecraft.client.render.TexturedRenderLayers;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.render.block.entity.state.BlockEntityRenderState;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.sevenstars.middleearth.block.special.beamlamp.BeamLampBlock;
import net.sevenstars.middleearth.block.special.lapidarytable.LapidaryTableBlock;
import net.sevenstars.middleearth.block.special.lapidarytable.LapidaryTableBlockEntity;
import net.sevenstars.middleearth.recipe.lapidary.LapidaryTools;
import org.jetbrains.annotations.Nullable;

/**
 * Draws the Lapidary Table's crank, wheel, lenses, lamp and the gem on the dop. Everything the frame needs is copied
 * from the block entity into {@link State} first, then submitted to the render queue.
 */
@Environment(EnvType.CLIENT)
public class LapidaryTableRenderer implements BlockEntityRenderer<LapidaryTableBlockEntity, LapidaryTableRenderer.State> {
    private static final float AXIS_Y = 10.5F / 16.0F;
    private static final float AXIS_Z = 8.0F / 16.0F;
    private static final float HANDLE_DEGREES_PER_TICK = 360.0F / 20.0F;
    private static final float WHEEL_DEGREES_PER_TICK = HANDLE_DEGREES_PER_TICK + 720.0F / 20.0F;
    private static final long TURN_TICKS = 360L;
    private static final float LAMP_SCALE = 0.5F;
    private static final float LAMP_X = 13, LAMP_Y = 12, LAMP_Z = 13;
    private static final float LAMP_TURN = 45;
    private static final float DOP_GEM_X = 7.95F, DOP_GEM_Y = 16.65F, DOP_GEM_Z = 8;
    private static final float GEM_SCALE = 0.3F;

    private final ItemModelManager itemModels;

    public LapidaryTableRenderer(BlockEntityRendererFactory.Context context) {
        this.itemModels = context.itemModelManager();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void updateRenderState(LapidaryTableBlockEntity table, State state, float tickProgress, Vec3d cameraPos,
                                  ModelCommandRenderer.@Nullable CrumblingOverlayCommand crumblingOverlay) {
        BlockEntityRenderer.super.updateRenderState(table, state, tickProgress, cameraPos, crumblingOverlay);
        BlockState block = table.getCachedState();
        state.visible = block.contains(LapidaryTableBlock.FACING) && table.getWorld() != null;
        if (!state.visible) {
            return;
        }
        boolean cutting = block.get(LapidaryTableBlock.CUTTING);
        state.facing = block.get(LapidaryTableBlock.FACING);
        state.ticks = cutting ? (table.getWorld().getTime() % TURN_TICKS) + tickProgress : 0;
        state.wheel = wheel(table.upgrade(LapidaryTools.Slot.WHEEL));
        state.lens = lens(table.upgrade(LapidaryTools.Slot.LENSES));
        ItemStack lamp = table.upgrade(LapidaryTools.Slot.LAMP);
        state.lamp = lamp.getItem() instanceof BlockItem lampItem ? lampItem.getBlock() : null;
        state.lampLit = cutting;
        itemModels.clearAndUpdate(state.cutGem, table.getCutGem(), ItemDisplayContext.FIXED, table.getWorld(), null,
            (int) table.getPos().asLong());
    }

    @Override
    public void render(State state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState cameraState) {
        if (!state.visible) {
            return;
        }
        int light = state.lightmapCoordinates;
        int overlay = OverlayTexture.DEFAULT_UV;

        matrices.push();
        matrices.translate(0.5F, 0.0F, 0.5F);
        matrices.multiply(RotationAxis.NEGATIVE_Y.rotationDegrees(yRotation(state.facing)));
        matrices.translate(-0.5F, 0.0F, -0.5F);

        renderSpinning(LapidaryModels.HANDLE, state.ticks * HANDLE_DEGREES_PER_TICK, matrices, queue, light, overlay);
        renderSpinning(state.wheel, state.ticks * WHEEL_DEGREES_PER_TICK, matrices, queue, light, overlay);
        submit(state.lens, matrices, queue, light, overlay);
        if (state.lens != LapidaryModels.LENS) {
            LapidaryModels glass = state.lens == LapidaryModels.LENS_REFINED
                ? LapidaryModels.LENS_GLASS_REFINED : LapidaryModels.LENS_GLASS_EXQUISITE;
            queue.submitBlockStateModel(matrices, TexturedRenderLayers.getBlockTranslucentCull(), glass.model(),
                1, 1, 1, light, overlay, 0);
        }
        if (state.lamp != null) {
            renderLamp(state.lamp, state.lampLit, matrices, queue, light, overlay);
        }
        if (!state.cutGem.isEmpty()) {
            matrices.push();
            matrices.translate(DOP_GEM_X / 16, DOP_GEM_Y / 16, DOP_GEM_Z / 16);
            matrices.scale(GEM_SCALE, GEM_SCALE, GEM_SCALE);
            state.cutGem.render(matrices, queue, light, overlay, 0);
            matrices.pop();
        }
        matrices.pop();
    }

    private static void submit(LapidaryModels part, MatrixStack matrices, OrderedRenderCommandQueue queue, int light,
                               int overlay) {
        queue.submitBlockStateModel(matrices, RenderLayers.cutout(), part.model(), 1, 1, 1, light, overlay, 0);
    }

    private static LapidaryModels wheel(ItemStack wheel) {
        LapidaryTools tier = LapidaryTools.tierOf(wheel.getItem());
        return tier == null ? LapidaryModels.WHEEL
            : tier == LapidaryTools.RELIC ? LapidaryModels.WHEEL_KHAZAD : LapidaryModels.WHEEL_ENHANCED;
    }

    private static LapidaryModels lens(ItemStack lenses) {
        LapidaryTools tier = LapidaryTools.tierOf(lenses.getItem());
        return tier == null ? LapidaryModels.LENS
            : tier == LapidaryTools.RELIC ? LapidaryModels.LENS_EXQUISITE : LapidaryModels.LENS_REFINED;
    }

    private static void renderLamp(Block lamp, boolean lit, MatrixStack matrices, OrderedRenderCommandQueue queue,
                                   int light, int overlay) {
        BlockState state = lamp.getDefaultState();
        if (state.contains(BeamLampBlock.FACING)) {
            state = state.with(BeamLampBlock.FACING, Direction.NORTH);
        }
        if (state.contains(BeamLampBlock.LIT)) {
            state = state.with(BeamLampBlock.LIT, lit);
        }
        matrices.push();
        matrices.translate(LAMP_X / 16, LAMP_Y / 16, LAMP_Z / 16);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(LAMP_TURN));
        matrices.scale(LAMP_SCALE, LAMP_SCALE, LAMP_SCALE);
        matrices.translate(-0.5F, 0, -0.5F);
        queue.submitBlock(matrices, state, light, overlay, 0);
        matrices.pop();
    }

    private static void renderSpinning(LapidaryModels part, float degrees, MatrixStack matrices,
                                       OrderedRenderCommandQueue queue, int light, int overlay) {
        matrices.push();
        matrices.translate(0.0F, AXIS_Y, AXIS_Z);
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(degrees));
        matrices.translate(0.0F, -AXIS_Y, -AXIS_Z);
        submit(part, matrices, queue, light, overlay);
        matrices.pop();
    }

    /** The handle reaches past the block's edge. */
    @Override
    public boolean rendersOutsideBoundingBox() {
        return true;
    }

    private static float yRotation(Direction facing) {
        return switch (facing) {
            case EAST -> 90.0F;
            case SOUTH -> 180.0F;
            case WEST -> 270.0F;
            default -> 0.0F;
        };
    }

    public static class State extends BlockEntityRenderState {
        public final ItemRenderState cutGem = new ItemRenderState();
        public boolean visible;
        public Direction facing = Direction.NORTH;
        public float ticks;
        public LapidaryModels wheel = LapidaryModels.WHEEL;
        public LapidaryModels lens = LapidaryModels.LENS;
        public @Nullable Block lamp;
        public boolean lampLit;
    }
}
