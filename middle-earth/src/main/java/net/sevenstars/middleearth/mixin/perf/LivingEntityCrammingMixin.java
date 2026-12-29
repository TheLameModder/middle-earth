package net.sevenstars.middleearth.mixin.perf;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalIntRef;
import net.minecraft.entity.Entity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.math.Box;
import net.minecraft.world.World;
import net.sevenstars.middleearth.perf.crowd.CrowdPush;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import java.util.List;

// Packed crowds search and push a capped number of neighbours each tick; see CrowdPush
@Mixin(LivingEntity.class)
public abstract class LivingEntityCrammingMixin {
    @WrapOperation(method = "tickCramming", require = 1,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/world/World;getCrammedEntities(Lnet/minecraft/entity/Entity;Lnet/minecraft/util/math/Box;)Ljava/util/List;"))
    private List<Entity> middleearth$crammed(World world, Entity self, Box box, Operation<List<Entity>> original) {
        return CrowdPush.crammed(world, (LivingEntity) (Object) this, box, original);
    }

    @WrapOperation(method = "tickCramming", require = 1,
            at = @At(value = "INVOKE", target = "Lnet/minecraft/entity/LivingEntity;pushAway(Lnet/minecraft/entity/Entity;)V"))
    private void middleearth$push(LivingEntity self, Entity other, Operation<Void> original, @Share("pushed") LocalIntRef pushed) {
        CrowdPush.push(self, other, pushed, original);
    }
}
