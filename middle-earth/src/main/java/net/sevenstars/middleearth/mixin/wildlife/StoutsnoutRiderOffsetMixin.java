package net.sevenstars.middleearth.mixin.wildlife;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.client.render.entity.EntityRenderManager;
import net.minecraft.client.render.entity.state.EntityRenderState;
import net.minecraft.util.math.Vec3d;
import net.sevenstars.middleearth.features.wildlife.animals.StoutsnoutRide;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/** Draws a Stoutsnout's rider lowered by the gait's dip; the one offset also places their fire and shadow. */
@Mixin(EntityRenderManager.class)
public abstract class StoutsnoutRiderOffsetMixin {
    @ModifyExpressionValue(method = "render(Lnet/minecraft/client/render/entity/state/EntityRenderState;Lnet/minecraft/client/render/state/CameraRenderState;DDDLnet/minecraft/client/util/math/MatrixStack;Lnet/minecraft/client/render/command/OrderedRenderCommandQueue;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/render/entity/EntityRenderer;getPositionOffset(Lnet/minecraft/client/render/entity/state/EntityRenderState;)Lnet/minecraft/util/math/Vec3d;"))
    private Vec3d middleEarth$stoutsnoutRideDip(Vec3d offset, @Local(argsOnly = true) EntityRenderState state) {
        return StoutsnoutRide.offset(state, offset);
    }
}
