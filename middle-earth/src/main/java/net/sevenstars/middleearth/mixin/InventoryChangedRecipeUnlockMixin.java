package net.sevenstars.middleearth.mixin;

import net.minecraft.advancement.criterion.InventoryChangedCriterion;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.server.network.ServerPlayerEntity;
import net.sevenstars.middleearth.features.recipeunlocks.RecipeUnlocks;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The recipe-unlock index (RecipeUnlocks) is checked wherever vanilla fires its inventory_changed trigger. */
@Mixin(InventoryChangedCriterion.class)
public abstract class InventoryChangedRecipeUnlockMixin {
    @Inject(method = "trigger(Lnet/minecraft/server/network/ServerPlayerEntity;Lnet/minecraft/entity/player/PlayerInventory;Lnet/minecraft/item/ItemStack;)V",
            at = @At("HEAD"), require = 1)
    private void middleearth$unlockRecipes(ServerPlayerEntity player, PlayerInventory inventory, ItemStack stack, CallbackInfo ci) {
        RecipeUnlocks.onInventoryChanged(player, stack);
    }
}
