package net.sevenstars.middleearth.mixin.world;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.block.BlockState;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemPlacementContext;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.World;
import net.sevenstars.middleearth.features.world.event.WorldEventSources;
import net.sevenstars.middleearth.features.world.event.WorldEventType;
import net.sevenstars.middleearth.features.world.placed.PlacedBlocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

// World Update block place event, and the placed-block record for players and dispensers
@Mixin(BlockItem.class)
public class BlockItemPlaceMixin {
    @Inject(method = "place(Lnet/minecraft/item/ItemPlacementContext;)Lnet/minecraft/util/ActionResult;", at = @At("RETURN"))
    private void me$worldPlace(ItemPlacementContext context, CallbackInfoReturnable<ActionResult> cir) {
        if (cir.getReturnValue().isAccepted() && context.getPlayer() instanceof ServerPlayerEntity player) {
            BlockPos pos = context.getBlockPos();
            WorldEventSources.block(WorldEventType.BLOCK_PLACE, player, pos, context.getWorld().getBlockState(pos));
        }
    }

    // At the call, so items that override postPlacement are covered too; it runs only once the block is down
    @WrapOperation(method = "place(Lnet/minecraft/item/ItemPlacementContext;)Lnet/minecraft/util/ActionResult;",
        at = @At(value = "INVOKE", target = "Lnet/minecraft/item/BlockItem;postPlacement(Lnet/minecraft/util/math/BlockPos;Lnet/minecraft/world/World;Lnet/minecraft/entity/player/PlayerEntity;Lnet/minecraft/item/ItemStack;Lnet/minecraft/block/BlockState;)Z"))
    private boolean me$recordPlaced(BlockItem item, BlockPos pos, World world, PlayerEntity player, ItemStack stack, BlockState state, Operation<Boolean> original) {
        if (!world.isClient()) PlacedBlocks.onPlaced(world, pos, state);
        return original.call(item, pos, world, player, stack, state);
    }
}
