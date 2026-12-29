package net.sevenstars.middleearth.features.wildlife.animals;

import net.fabricmc.api.EnvType;
import net.fabricmc.api.Environment;
import net.fabricmc.fabric.api.client.rendering.v1.RenderStateDataKey;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.render.entity.animation.AnimationDefinition;
import net.minecraft.client.render.entity.animation.Keyframe;
import net.minecraft.client.render.entity.animation.Transformation;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.client.render.entity.state.BipedEntityRenderState;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import org.joml.Vector3f;

import java.util.List;

/**
 * How a rider sits a Stoutsnout of either size, as drawn: legs spread down the flanks, and a dip and lean in step with
 * the boar's own walk or run. Positions and hitboxes never move, so this costs the server nothing, and the dip only
 * ever lowers the rider from the seat, so a rider who clears a doorway at rest clears it at the run. Render thread only.
 */
@Environment(EnvType.CLIENT)
public final class StoutsnoutRide {
    public static final RenderStateDataKey<Ride> RIDE = RenderStateDataKey.create(() -> "middle-earth:stoutsnout_ride");
    private static final float BOAR_PX = 1.0F / 16, PLAYER_PX = 0.9375F / 16;
    // a player's leg, hip to foot, is 12 px long and 4 wide, and its hip sits 1.9 px off the middle
    private static final float LEG_LENGTH = 12, LEG_HALF_WIDTH = 2, HIP_OFFSET = 1.9F * PLAYER_PX;
    private static final float BARREL_HALF_WIDTH = 7 * BOAR_PX;
    private static final float LEG_PITCH = -0.6F, VANILLA_LEG_ROLL = 0.07853982F;
    private static final String BODY = "body_hair";
    // the speeds and strengths StoutsnoutRenderer plays its walk and run at
    static final Gait WALK = Gait.of(StoutsnoutAnimations.WALK, 2.0F, 2.5F);
    static final Gait RUN = Gait.of(StoutsnoutAnimations.RUN, 1.0F, 2.0F);
    private static final float CAMERA_SHARE = 1.0F / 3, CAMERA_MAX = 0.04F;
    private static final Vector3f SCRATCH = new Vector3f();

    /** This frame's dip in blocks, lean in radians, and leg spread in radians. */
    public record Ride(float drop, float lean, float legRoll) {
    }

    private StoutsnoutRide() {
    }

    /** Each entity's render state: a Stoutsnout's rider gets this frame's seat, anyone else none. */
    public static void capture(Entity entity, EntityRenderState state, float tickProgress) {
        if (entity.getVehicle() instanceof StoutsnoutEntity boar) {
            float scale = scaleOf(boar);
            Gait gait = gaitOf(boar);
            float progress = boar.limbAnimator.getAnimationProgress(tickProgress), amplitude = boar.limbAnimator.getAmplitude(tickProgress);
            state.setData(RIDE, new Ride(gait.drop(progress, amplitude) * scale, gait.lean(progress, amplitude), legRoll(scale)));
        } else if (state.getData(RIDE) != null) {
            state.setData(RIDE, null);
        }
    }

    /** Where the rider is drawn: lowered by the dip, never raised. */
    public static Vec3d offset(EntityRenderState state, Vec3d offset) {
        Ride ride = state.getData(RIDE);
        return ride == null || ride.drop() == 0 ? offset : offset.add(0, -ride.drop(), 0);
    }

    /** The straddle and the lean, over the riding pose the model has just set. */
    public static void pose(BipedEntityModel<?> model, BipedEntityRenderState state) {
        Ride ride = state.getData(RIDE);
        if (ride == null) return;
        model.rightLeg.pitch = LEG_PITCH;
        model.rightLeg.yaw = 0;
        model.rightLeg.roll = ride.legRoll();
        model.leftLeg.pitch = LEG_PITCH;
        model.leftLeg.yaw = 0;
        model.leftLeg.roll = -ride.legRoll();
        model.getRootPart().pitch += ride.lean();
    }

    /** A first-person rider's view sinks with a third of the dip, capped; vanilla calls this only with View Bobbing on. */
    public static void bobCamera(MatrixStack matrices, float tickProgress) {
        MinecraftClient client = MinecraftClient.getInstance();
        Entity camera = client.getCameraEntity();
        if (camera == null || !(camera.getVehicle() instanceof StoutsnoutEntity boar) || !client.options.getPerspective().isFirstPerson()) return;
        float progress = boar.limbAnimator.getAnimationProgress(tickProgress), amplitude = boar.limbAnimator.getAmplitude(tickProgress);
        float drop = Math.min(CAMERA_MAX, gaitOf(boar).drop(progress, amplitude) * scaleOf(boar) * CAMERA_SHARE);
        if (drop > 0) matrices.translate(0, drop, 0);
    }

    /** How far each leg spreads so its foot clears the barrel; never less than vanilla's own riding pose. */
    static float legRoll(float scale) {
        float reach = (BARREL_HALF_WIDTH * scale - HIP_OFFSET) / PLAYER_PX;
        double radius = Math.hypot(LEG_LENGTH, LEG_HALF_WIDTH);
        float roll = (float) (Math.atan2(LEG_HALF_WIDTH, LEG_LENGTH) + Math.asin(Math.min(1.0, reach / radius)));
        return Math.max(VANILLA_LEG_ROLL, roll);
    }

    private static float scaleOf(StoutsnoutEntity boar) {
        return boar instanceof GreatStoutsnoutEntity ? Stoutsnouts.GREAT_SCALE : 1.0F;
    }

    private static Gait gaitOf(StoutsnoutEntity boar) {
        return StoutsnoutRenderer.running(boar) ? RUN : WALK;
    }

    /** One gait's body dip and lean, read from its animation at the moment the model plays it. */
    record Gait(float length, float speed, float strength, Transformation dip, Transformation lean) {
        static Gait of(AnimationDefinition definition, float speed, float strength) {
            Transformation dip = null, lean = null;
            for (Transformation transformation : definition.boneAnimations().getOrDefault(BODY, List.of())) {
                if (transformation.target() == Transformation.Targets.MOVE_ORIGIN) dip = transformation;
                else if (transformation.target() == Transformation.Targets.ROTATE) lean = transformation;
            }
            return new Gait(definition.lengthInSeconds(), speed, strength, dip, lean);
        }

        /** How far the body sinks below rest, in blocks at the Stoutsnout's own size; a rise counts as none. */
        float drop(float progress, float amplitude) {
            return dip == null ? 0 : Math.max(0, sample(dip, progress, amplitude).y()) * BOAR_PX;
        }

        float lean(float progress, float amplitude) {
            return lean == null ? 0 : sample(lean, progress, amplitude).x();
        }

        // vanilla Animation's keyframe walk, at the time and strength Animation.applyWalking gives it
        private Vector3f sample(Transformation transformation, float progress, float amplitude) {
            float seconds = (long) (progress * 50.0F * speed) / 1000.0F % length;
            float scale = Math.min(amplitude * strength, 1.0F);
            Keyframe[] keys = transformation.keyframes();
            int next = 0;
            while (next < keys.length && seconds > keys[next].timestamp()) next++;
            int start = Math.max(0, next - 1), end = Math.min(keys.length - 1, start + 1);
            float delta = end == start ? 0 : MathHelper.clamp((seconds - keys[start].timestamp()) / (keys[end].timestamp() - keys[start].timestamp()), 0, 1);
            return keys[end].interpolation().apply(SCRATCH, delta, keys, start, end, scale);
        }
    }
}
