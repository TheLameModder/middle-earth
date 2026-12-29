package net.sevenstars.middleearth.features.cooking.brew.client;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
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
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.sevenstars.middleearth.features.cooking.brew.SetDrinksBlock;
import net.sevenstars.middleearth.features.cooking.brew.SetDrinksBlockEntity;
import net.sevenstars.middleearth.features.cooking.brew.SetDrinksLayout;
import org.jetbrains.annotations.Nullable;

/**
 * Draws each set-down vessel from its own item model, centred in its quarter with its handle turned out of the block,
 * or alone in the middle for a large vessel. Bottles and decanters are drawn at full size, one texel to a block pixel
 * like the blocks around them; tankards, cups and the wine glass at the scale they're held, so a texel is the same size
 * on the table as in the hand. The small turns come from the block's position, so a row of tables doesn't look stamped.
 */
@Environment(EnvType.CLIENT)
public class SetDrinksRenderer implements BlockEntityRenderer<SetDrinksBlockEntity, SetDrinksRenderer.State> {
    /** The scale small vessels are held at, in first and third person alike. */
    private static final float SMALL_SCALE = 0.6F;
    private final ItemModelManager itemModelManager;

    public SetDrinksRenderer(BlockEntityRendererFactory.Context context) {
        this.itemModelManager = context.itemModelManager();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void updateRenderState(SetDrinksBlockEntity entity, State state, float tickProgress, Vec3d cameraPos,
                                  ModelCommandRenderer.@Nullable CrumblingOverlayCommand crumblingOverlay) {
        BlockEntityRenderer.super.updateRenderState(entity, state, tickProgress, cameraPos, crumblingOverlay);
        state.large = entity.getCachedState().getOrEmpty(SetDrinksBlock.LARGE).orElse(false);
        for (int i = 0; i < 4; i++) {
            ItemStack stack = entity.get(i);
            state.scales[i] = SetDrinksBlock.isSmall(stack) ? SMALL_SCALE : 1F;
            if (stack.isEmpty()) state.items[i].clear();
            else itemModelManager.clearAndUpdate(state.items[i], stack, ItemDisplayContext.NONE, entity.getWorld(), null, i);
        }
    }

    @Override
    public void render(State state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState cameraState) {
        long seed = MathHelper.hashCode(state.pos.getX(), state.pos.getY(), state.pos.getZ());
        if (state.large) {
            if (!state.items[0].isEmpty()) draw(state, 0, 0.5, 0.5, SetDrinksLayout.largeYaw(seed), matrices, queue);
            return;
        }
        for (int i = 0; i < 4; i++) {
            if (state.items[i].isEmpty()) continue;
            draw(state, i, SetDrinksLayout.centreX(i), SetDrinksLayout.centreZ(i), SetDrinksLayout.quarterYaw(seed, i), matrices, queue);
        }
    }

    private static void draw(State state, int i, double x, double z, float yaw, MatrixStack matrices, OrderedRenderCommandQueue queue) {
        float scale = state.scales[i];
        matrices.push();
        // item models are drawn about their centre, so lifting by half the drawn size stands a vessel on the table top
        matrices.translate(x, scale / 2, z);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(yaw));
        matrices.scale(scale, scale, scale);
        state.items[i].render(matrices, queue, state.lightmapCoordinates, OverlayTexture.DEFAULT_UV, 0);
        matrices.pop();
    }

    public static class State extends BlockEntityRenderState {
        public final ItemRenderState[] items = {new ItemRenderState(), new ItemRenderState(), new ItemRenderState(), new ItemRenderState()};
        public final float[] scales = {1, 1, 1, 1};
        public boolean large;
    }
}
