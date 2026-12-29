package net.sevenstars.middleearth.features.wildlife.animals;

import net.minecraft.client.model.Dilation;
import net.minecraft.client.model.ModelData;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.model.ModelPartBuilder;
import net.minecraft.client.model.ModelPartData;
import net.minecraft.client.model.ModelTransform;
import net.minecraft.client.model.TexturedModelData;
import net.minecraft.client.render.command.OrderedRenderCommandQueue;
import net.minecraft.client.render.entity.AbstractHorseEntityRenderer;
import net.minecraft.client.render.entity.EntityRendererFactory;
import net.minecraft.client.render.entity.feature.FeatureRenderer;
import net.minecraft.client.render.entity.feature.FeatureRendererContext;
import net.minecraft.client.render.entity.model.EntityModel;
import net.minecraft.client.render.entity.model.EntityModelLayer;
import net.minecraft.client.render.entity.model.ModelTransformer;
import net.minecraft.client.render.entity.state.DonkeyEntityRenderState;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.sevenstars.middleearth.MiddleEarth;

/*
 * Shire pony, on the asset repo's pony model (Resources/Models/Entity/Pony/pony.bbmodel) and its 64x80 sheet. The
 * cube coordinates below are the bbmodel's own, grouped into a body, a head on the neck, a tail and four legs,
 * with joints where those bend. The pony moves with its own short animation on those joints: legs swing when
 * walking, the head follows the look and drops to graze, the forehand lifts when it rears and the tail swishes.
 * The saddle and halter are painted on the coat sheet and shown while saddled. Chests use the vanilla donkey's
 * chest pixels on their own layer.
 */
public class ShirePonyRenderer extends AbstractHorseEntityRenderer<ShirePonyEntity, ShirePonyRenderer.State, ShirePonyRenderer.Model> {
    public static final EntityModelLayer LAYER = new EntityModelLayer(MiddleEarth.id("shire_pony"), "main");
    public static final EntityModelLayer BABY_LAYER = new EntityModelLayer(MiddleEarth.id("shire_pony_baby"), "main");
    public static final EntityModelLayer CHEST_LAYER = new EntityModelLayer(MiddleEarth.id("shire_pony"), "chest");
    public static final EntityModelLayer BABY_CHEST_LAYER = new EntityModelLayer(MiddleEarth.id("shire_pony_baby"), "chest");
    // chestnut is the repo sheet; the other coats are palette swaps of it
    private static final String[] COATS = {"bay", "chestnut", "grey", "black", "dun", "bay_blaze"};
    private static final Identifier[] TEXTURES = new Identifier[COATS.length];
    private static final Identifier DONKEY_TEXTURE = Identifier.ofVanilla("textures/entity/horse/donkey.png");

    static {
        for (int i = 0; i < COATS.length; i++) TEXTURES[i] = MiddleEarth.id("textures/entity/shire_pony/" + COATS[i] + ".png");
    }

    public ShirePonyRenderer(EntityRendererFactory.Context context) {
        super(context, new Model(context.getPart(LAYER)), new Model(context.getPart(BABY_LAYER)));
        addFeature(new ChestFeature(this, new Model(context.getPart(CHEST_LAYER)), new Model(context.getPart(BABY_CHEST_LAYER))));
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void updateRenderState(ShirePonyEntity pony, State state, float tickProgress) {
        super.updateRenderState(pony, state, tickProgress);
        state.hasChest = pony.hasChest();
        state.coat = pony.getCoat();
    }

    @Override
    public Identifier getTexture(State state) {
        return TEXTURES[state.coat];
    }

    public static class State extends DonkeyEntityRenderState {
        public int coat;
    }

    /** Donkey chests on the pony's flanks, posed by the pony's own animation. */
    private static class ChestFeature extends FeatureRenderer<State, Model> {
        private static final int NO_TINT = -1, LAYER_ORDER = 1;
        private final Model adult;
        private final Model baby;

        ChestFeature(FeatureRendererContext<State, Model> context, Model adult, Model baby) {
            super(context);
            this.adult = adult;
            this.baby = baby;
        }

        @Override
        public void render(MatrixStack matrices, OrderedRenderCommandQueue queue, int light, State state, float limbAngle, float limbDistance) {
            if (state.hasChest) render(state.baby ? baby : adult, DONKEY_TEXTURE, matrices, queue, light, state, NO_TINT, LAYER_ORDER);
        }
    }

    public static class Model extends EntityModel<State> {
        private static final int SHEET_WIDTH = 64, SHEET_HEIGHT = 80, DONKEY_SHEET = 64;
        private static final float BABY_SCALE = 0.6F;
        // joints in model space (y down from 24 above the ground)
        private static final float[] BODY_JOINT = {0, 12, 7}, HEAD_JOINT = {0, 11, -6}, TAIL_JOINT = {0, 7, 9};
        private static final float LEG_X = 3, LEG_TOP = 17, HIND_Z = 7, FRONT_Z = -7;
        // donkey chest box (uv 26,21 on the donkey sheet) hung on the flanks just behind the saddle's middle
        private static final float CHEST_X = 6, CHEST_Y = 8, CHEST_Z = 3;
        // animation
        private static final float WALK_RATE = 0.6662F, WALK_SWING = 0.7F, MAX_HEAD_YAW = 20, GRAZE_PITCH = 2.2F;
        private static final float REAR_PITCH = -0.785F, REAR_FORELEG = -1.0F, PADDLE_RATE = 0.6F, PADDLE = 0.3F;
        private static final float TAIL_REST = 0.15F, TAIL_LIFT = 0.3F, SWISH_RATE = 0.7F, SWISH = 0.5F;
        // the tail bobs and sways with the stride, trailing the hind legs
        private static final float TAIL_LAG = 0.8F, TAIL_BOB = 0.1F, TAIL_SWAY = 0.08F;

        private final ModelPart body, head, tail, leftHindLeg, rightHindLeg, leftFrontLeg, rightFrontLeg;
        private final ModelPart saddle, halter, noseband;

        public Model(ModelPart root) {
            super(root);
            body = root.getChild("body");
            head = body.getChild("head_parts");
            tail = body.getChild("tail");
            leftHindLeg = root.getChild("left_hind_leg");
            rightHindLeg = root.getChild("right_hind_leg");
            leftFrontLeg = body.getChild("left_front_leg");
            rightFrontLeg = body.getChild("right_front_leg");
            saddle = body.getChild("saddle");
            halter = head.getChild("halter");
            noseband = head.getChild("noseband");
        }

        @Override
        public void setAngles(State state) {
            super.setAngles(state);
            saddle.visible = halter.visible = noseband.visible = !state.saddleStack.isEmpty();
            float rear = state.angryAnimationProgress;
            float walk = MathHelper.cos(state.limbSwingAnimationProgress * WALK_RATE) * WALK_SWING * state.limbSwingAmplitude * (1 - rear);
            body.pitch = REAR_PITCH * rear;
            head.yaw = MathHelper.clamp(state.relativeHeadYaw, -MAX_HEAD_YAW, MAX_HEAD_YAW) * MathHelper.RADIANS_PER_DEGREE;
            head.pitch = MathHelper.lerp(state.eatingGrassAnimationProgress, state.pitch * MathHelper.RADIANS_PER_DEGREE, GRAZE_PITCH) - body.pitch;
            leftHindLeg.pitch = walk;
            rightHindLeg.pitch = -walk;
            float paddle = MathHelper.cos(state.age * PADDLE_RATE) * PADDLE * rear;
            leftFrontLeg.pitch = -walk + REAR_FORELEG * rear + paddle;
            rightFrontLeg.pitch = walk + REAR_FORELEG * rear - paddle;
            float stride = state.limbSwingAnimationProgress * WALK_RATE - TAIL_LAG;
            float stridePower = state.limbSwingAmplitude * (1 - rear);
            tail.pitch = TAIL_REST + TAIL_LIFT * state.limbSwingAmplitude + MathHelper.cos(stride) * TAIL_BOB * stridePower;
            float sway = MathHelper.sin(stride) * TAIL_SWAY * stridePower;
            tail.yaw = state.waggingTail ? MathHelper.cos(state.age * SWISH_RATE) * SWISH : sway;
        }

        public static TexturedModelData getTexturedModelData() {
            return TexturedModelData.of(pony(true), SHEET_WIDTH, SHEET_HEIGHT);
        }

        public static TexturedModelData getBabyTexturedModelData() {
            return getTexturedModelData().transform(ModelTransformer.scaling(BABY_SCALE));
        }

        /** The pony's joints with donkey chests on the flanks and nothing else, for the chest layer. */
        public static TexturedModelData getChestTexturedModelData(boolean baby) {
            ModelData data = pony(false);
            ModelPartData body = data.getRoot().getChild("body");
            ModelPartBuilder chest = ModelPartBuilder.create().uv(26, 21).cuboid(-4, 0, -2, 8, 8, 3);
            body.addChild("left_chest", chest, ModelTransform.of(CHEST_X, CHEST_Y - BODY_JOINT[1], CHEST_Z - BODY_JOINT[2], 0, -MathHelper.HALF_PI, 0));
            body.addChild("right_chest", chest, ModelTransform.of(-CHEST_X, CHEST_Y - BODY_JOINT[1], CHEST_Z - BODY_JOINT[2], 0, MathHelper.HALF_PI, 0));
            TexturedModelData chests = TexturedModelData.of(data, DONKEY_SHEET, DONKEY_SHEET);
            return baby ? chests.transform(ModelTransformer.scaling(BABY_SCALE)) : chests;
        }

        /** The pony's part tree with no cuboids, for layers that hang their own pieces on it. */
        public static ModelData getEmptyModelData() {
            return pony(false);
        }

        // three nudges off the bbmodel keep faces out of each other's planes, so none flicker: the tail's front off
        // the rump, the neck's front off the chest, and the noseband's top and bottom off the halter's
        private static final float UNSHARE = 0.1F, NECK_SET_BACK = 0.05F, NOSEBAND_DILATION = 0.3F;

        // every cube as the bbmodel lists it (from, to), but for those nudges; joint() turns joints into each parent's space
        private static ModelData pony(boolean skin) {
            ModelData data = new ModelData();
            ModelPartData root = data.getRoot();
            ModelPartData body = root.addChild("body", cube(skin, 6, 0, false, -5, 7, -9, 5, 17, 9, 0, BODY_JOINT),
                ModelTransform.origin(BODY_JOINT[0], BODY_JOINT[1], BODY_JOINT[2]));
            body.addChild("saddle", cube(skin, 0, 62, false, -5, 8, -3, 5, 17, 6, 0.5F, BODY_JOINT), ModelTransform.NONE);
            body.addChild("tail", cube(skin, 8, 0, false, -1.5F, 3, 9 + UNSHARE, 1.5F, 17, 13 + UNSHARE, 0, TAIL_JOINT), joint(TAIL_JOINT, BODY_JOINT));
            ModelPartData head = body.addChild("head_parts", cube(skin, 44, 48, false, -2, 13, -8.95F + NECK_SET_BACK, 2, 20, -2.95F + NECK_SET_BACK, 0, HEAD_JOINT),
                joint(HEAD_JOINT, BODY_JOINT));
            head.addChild("head", cube(skin, 0, 28, false, -3, 20, -8.95F, 3, 25, -2.95F, 0, HEAD_JOINT), ModelTransform.NONE);
            head.addChild("muzzle", cube(skin, 16, 39, false, -2, 20, -12.95F, 2, 25, -8.95F, 0, HEAD_JOINT), ModelTransform.NONE);
            head.addChild("halter", cube(skin, 0, 50, false, -3, 20, -8.95F, 3, 25, -2.95F, 0.2F, HEAD_JOINT), ModelTransform.NONE);
            head.addChild("noseband", cube(skin, 24, 31, false, -2, 20, -10.95F, 2, 25, -8.95F, NOSEBAND_DILATION, HEAD_JOINT), ModelTransform.NONE);
            head.addChild("mane", cube(skin, 0, 0, true, -1, 13, -3, 1, 25, -1, 0, HEAD_JOINT), ModelTransform.NONE);
            head.addChild("mane_shell", cube(skin, 36, 28, false, -3, 14, -9, 3, 26, -1, 0.3F, HEAD_JOINT), ModelTransform.NONE);
            head.addChild("crest", cube(skin, 44, 0, false, -1, 25, -9, 1, 26, -1, 0, HEAD_JOINT), ModelTransform.NONE);
            head.addChild("left_ear", cube(skin, 0, 50, false, 0.5F, 25, -4, 2.5F, 27, -3, 0, HEAD_JOINT), ModelTransform.NONE);
            head.addChild("right_ear", cube(skin, 0, 50, false, -2.5F, 25, -4, -0.5F, 27, -3, 0, HEAD_JOINT), ModelTransform.NONE);
            addLeg(root, "left_hind_leg", skin, false, LEG_X, HIND_Z, null);
            addLeg(root, "right_hind_leg", skin, true, -LEG_X, HIND_Z, null);
            addLeg(body, "left_front_leg", skin, false, LEG_X, FRONT_Z, BODY_JOINT);
            addLeg(body, "right_front_leg", skin, true, -LEG_X, FRONT_Z, BODY_JOINT);
            return data;
        }

        // legs are 4x7x4 columns jointed at the top; the right-hand ones are mirrored, as in the bbmodel
        private static void addLeg(ModelPartData parent, String name, boolean skin, boolean mirrored, float x, float z, float[] parentJoint) {
            float[] legJoint = {x, LEG_TOP, z};
            ModelPartBuilder cube = cube(skin, 0, 39, mirrored, x - 2, 0, z - 2, x + 2, 7, z + 2, 0, legJoint);
            parent.addChild(name, cube, parentJoint == null ? ModelTransform.origin(x, LEG_TOP, z) : joint(legJoint, parentJoint));
        }

        // a bbmodel cube (y up from the ground) as a cuboid around a joint in model space (y down from 24)
        private static ModelPartBuilder cube(boolean skin, int u, int v, boolean mirrored, float x1, float y1, float z1,
                                             float x2, float y2, float z2, float dilation, float[] joint) {
            ModelPartBuilder builder = ModelPartBuilder.create();
            if (!skin) return builder;
            if (mirrored) builder.mirrored();
            return builder.uv(u, v).cuboid(x1 - joint[0], 24 - y2 - joint[1], z1 - joint[2], x2 - x1, y2 - y1, z2 - z1, new Dilation(dilation));
        }

        private static ModelTransform joint(float[] child, float[] parent) {
            return joint(child[0], child[1], child[2], parent);
        }

        private static ModelTransform joint(float x, float y, float z, float[] parent) {
            return ModelTransform.origin(x - parent[0], y - parent[1], z - parent[2]);
        }
    }
}
