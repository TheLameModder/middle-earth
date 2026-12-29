package net.sevenstars.middleearth.client.renderer.block;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.minecraft.block.BlockState;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.render.block.entity.state.BlockEntityRenderState;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.sevenstars.middleearth.block.special.lapidarytable.GemStudyBenchBlock;
import net.sevenstars.middleearth.block.special.lapidarytable.GemStudyBenchBlockEntity;
import org.jetbrains.annotations.Nullable;

/** Turns the raw gem left on the Gem Study Bench's disc slowly in the candlelight. */
@Environment(EnvType.CLIENT)
public class GemStudyBenchRenderer implements BlockEntityRenderer<GemStudyBenchBlockEntity, GemStudyBenchRenderer.State> {
    /** Resting on the disc: its top plus the gem's half-height and a hair of clearance, in pixels. */
    private static final float GEM_Y = 14.25F + 1.44F + 0.1F;
    private static final float GEM_SCALE = 0.3F;
    private static final float DEGREES_PER_TICK = 2;

    private final ItemModelManager itemModels;

    public GemStudyBenchRenderer(BlockEntityRendererFactory.Context context) {
        this.itemModels = context.itemModelManager();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void updateRenderState(GemStudyBenchBlockEntity bench, State state, float tickProgress, Vec3d cameraPos,
                                  ModelCommandRenderer.@Nullable CrumblingOverlayCommand crumblingOverlay) {
        BlockEntityRenderer.super.updateRenderState(bench, state, tickProgress, cameraPos, crumblingOverlay);
        BlockState block = bench.getCachedState();
        state.visible = block.contains(GemStudyBenchBlock.FACING) && bench.getWorld() != null;
        if (!state.visible) {
            return;
        }
        state.spin = (bench.getWorld().getTime() + tickProgress) * DEGREES_PER_TICK;
        itemModels.clearAndUpdate(state.gem, bench.getStudyGem(), ItemDisplayContext.FIXED, bench.getWorld(), null,
            (int) bench.getPos().asLong());
    }

    @Override
    public void render(State state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState cameraState) {
        if (!state.visible || state.gem.isEmpty()) {
            return;
        }
        matrices.push();
        matrices.translate(0.5F, GEM_Y / 16, 0.5F);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(state.spin));
        matrices.scale(GEM_SCALE, GEM_SCALE, GEM_SCALE);
        state.gem.render(matrices, queue, state.lightmapCoordinates, OverlayTexture.DEFAULT_UV, 0);
        matrices.pop();
    }

    public static class State extends BlockEntityRenderState {
        public final ItemRenderState gem = new ItemRenderState();
        public boolean visible;
        public float spin;
    }
}
