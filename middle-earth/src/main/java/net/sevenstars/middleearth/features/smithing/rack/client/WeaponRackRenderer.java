package net.sevenstars.middleearth.features.smithing.rack.client;

import net.minecraft.block.HorizontalFacingBlock;
import net.minecraft.client.item.ItemModelManager;
import net.minecraft.client.render.OverlayTexture;
import net.minecraft.client.render.WorldRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRenderer;
import net.minecraft.client.render.block.entity.BlockEntityRendererFactory;
import net.minecraft.client.render.block.entity.state.BlockEntityRenderState;
import net.minecraft.client.render.command.ModelCommandRenderer;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.item.ItemRenderState;
import net.minecraft.client.render.model.BakedQuad;
import net.minecraft.client.render.model.json.Transformation;
import net.minecraft.client.render.state.CameraRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemDisplayContext;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.Direction;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.World;
import net.sevenstars.middleearth.features.smithing.rack.SmithingRacks;
import net.sevenstars.middleearth.features.smithing.rack.WeaponRackBlock;
import net.sevenstars.middleearth.features.smithing.rack.WeaponRackBlockEntity;
import net.sevenstars.middleearth.mixin.smithing.ItemRenderStateAccessor;
import net.sevenstars.middleearth.mixin.smithing.LayerRenderStateAccessor;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import org.joml.Vector3fc;

import java.util.List;

/**
 * Racked weapons at the size they're held: each weapon's held (third-person) model is drawn with that model's own
 * scale, but without the hand's turn and offset, standing upright in the rack's middle plane.
 *
 * <p>A held sprite runs corner to corner, so it is turned 45 degrees to stand; swords and daggers (the blade-down tag)
 * a further half turn, point down. Each weapon is lowered until its art, not its sprite square, rests one pixel above
 * the rack's base: the art's extent is read once from the model's edge quads and kept until the model changes. Every
 * other weapon along the rack is turned about the vertical so neighbours lean apart.
 */
public class WeaponRackRenderer implements BlockEntityRenderer<WeaponRackBlockEntity, WeaponRackRenderer.State> {
    private static final float SEAT = 1F / 16;
    private static final float HEAD_UP_TURN = -45, BLADE_DOWN_TURN = 135;
    // generated item models face the viewer under this turn, as the fixed (item frame) display does
    private static final Vector3fc FACING_TURN = new Vector3f(0, 180, 0);
    private static final Vector3fc NO_SHIFT = new Vector3f();
    private static final float HALF_DIAGONAL = (float) Math.sqrt(0.5);
    private final ItemModelManager itemModelManager;

    public WeaponRackRenderer(BlockEntityRendererFactory.Context context) {
        itemModelManager = context.itemModelManager();
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void updateRenderState(WeaponRackBlockEntity rack, State state, float tickProgress, Vec3d cameraPos,
                                  ModelCommandRenderer.@Nullable CrumblingOverlayCommand crumblingOverlay) {
        BlockEntityRenderer.super.updateRenderState(rack, state, tickProgress, cameraPos, crumblingOverlay);
        World world = rack.getWorld();
        state.light = world == null ? 0xF000F0 : WorldRenderer.getLightmapCoordinates(world, rack.getPos());
        state.yaw = switch (rack.getCachedState().get(HorizontalFacingBlock.FACING)) {
            case EAST -> 90;
            case SOUTH -> 180;
            case WEST -> 270;
            default -> 0;
        };
        state.slots = rack.getCachedState().getBlock() instanceof WeaponRackBlock block ? block.slots() : new float[0];
        if (state.weapons.length != rack.size()) {
            state.weapons = new Racked[rack.size()];
            for (int i = 0; i < state.weapons.length; i++) state.weapons[i] = new Racked();
        }
        for (int i = 0; i < rack.size(); i++) {
            Racked racked = state.weapons[i];
            ItemStack stack = rack.weapon(i);
            itemModelManager.clearAndUpdate(racked.item, stack, ItemDisplayContext.THIRD_PERSON_RIGHT_HAND, world, null, (int) rack.getPos().asLong() + i);
            racked.down = stack.isIn(SmithingRacks.RACK_BLADE_DOWN) && !stack.isIn(SmithingRacks.RACK_HEAD_UP);
            stand(racked);
        }
    }

    /** Swaps each layer's hand transform for one keeping only its scale, and finds how far to lower the weapon. */
    private static void stand(Racked racked) {
        ItemRenderStateAccessor item = (ItemRenderStateAccessor) racked.item;
        int count = item.middleearth$layerCount();
        if (count == 0) return;
        ItemRenderState.LayerRenderState[] layers = item.middleearth$layers();
        Transformation held = ((LayerRenderStateAccessor) layers[0]).middleearth$transform();
        List<BakedQuad> quads = layers[0].getQuads();
        Object model = quads.isEmpty() ? null : quads.get(0);
        // identity checks: the transform and quads are the baked model's own objects, replaced on a resource reload
        if (held != racked.held || model != racked.model || racked.down != racked.wasDown) {
            racked.held = held;
            racked.model = model;
            racked.wasDown = racked.down;
            racked.upright = new Transformation(FACING_TURN, NO_SHIFT, held.scale());
            racked.lift = SEAT - lowest(layers, count, held.scale(), racked.down ? BLADE_DOWN_TURN : HEAD_UP_TURN);
        }
        // a model's layers share one display transform, so the first layer's scale stands for all of them
        for (int i = 0; i < count; i++) layers[i].setTransform(racked.upright);
    }

    /**
     * The lowest point of the weapon's art once stood up, relative to its centre. The generated model's two flat faces
     * span the whole sprite square, so only its edge quads, which outline the opaque pixels, are measured; a model
     * with none is measured whole, and one with no quads at all (drawn by a special renderer) by its square.
     */
    private static float lowest(ItemRenderState.LayerRenderState[] layers, int count, Vector3fc scale, float turn) {
        double sin = Math.sin(Math.toRadians(turn)), cos = Math.cos(Math.toRadians(turn));
        float edges = Float.MAX_VALUE, whole = Float.MAX_VALUE;
        for (int i = 0; i < count; i++) {
            for (BakedQuad quad : layers[i].getQuads()) {
                boolean flat = quad.face() == Direction.NORTH || quad.face() == Direction.SOUTH;
                for (int v = 0; v < BakedQuad.NUM_VERTICES; v++) {
                    Vector3fc p = quad.getPosition(v);
                    // centred and scaled, then the facing half turn (x mirrored), then the stand turn about z
                    float y = (float) (-(p.x() - 0.5F) * scale.x() * sin + (p.y() - 0.5F) * scale.y() * cos);
                    whole = Math.min(whole, y);
                    if (!flat) edges = Math.min(edges, y);
                }
            }
        }
        if (edges != Float.MAX_VALUE) return edges;
        return whole != Float.MAX_VALUE ? whole : -HALF_DIAGONAL * scale.y();
    }

    // weapons stand well above the rack and past the core block
    @Override
    public boolean rendersOutsideBoundingBox() {
        return true;
    }

    @Override
    public void render(State state, MatrixStack matrices, OrderedRenderCommandQueue queue, CameraRenderState cameraState) {
        matrices.push();
        // turn with the block (the model is drawn facing north)
        matrices.translate(0.5, 0, 0.5);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(-state.yaw));
        matrices.translate(-0.5, 0, -0.5);
        for (int i = 0; i < state.weapons.length && i < state.slots.length; i++) {
            Racked racked = state.weapons[i];
            if (racked.item.isEmpty()) continue;
            matrices.push();
            matrices.translate(state.slots[i] / 16, racked.lift, 0.5);
            if (i % 2 == 1) matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(180));
            matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(racked.down ? BLADE_DOWN_TURN : HEAD_UP_TURN));
            racked.item.render(matrices, queue, state.light, OverlayTexture.DEFAULT_UV, 0);
            matrices.pop();
        }
        matrices.pop();
    }

    /** One slot's weapon, with its upright transform and lift kept while its model stays the same. */
    static class Racked {
        final ItemRenderState item = new ItemRenderState();
        boolean down, wasDown;
        @Nullable Transformation held;
        @Nullable Object model;
        Transformation upright = Transformation.IDENTITY;
        float lift;
    }

    public static class State extends BlockEntityRenderState {
        Racked[] weapons = new Racked[0];
        float[] slots = new float[0];
        float yaw;
        int light;
    }
}
