package net.sevenstars.middleearth.test;

import com.mojang.authlib.GameProfile;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.advancement.criterion.Criteria;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.recipe.Recipe;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.features.recipeunlocks.RecipeUnlocks;

import java.util.List;
import java.util.UUID;

/**
 * The recipe-unlock index that replaced our per-recipe advancements: an item entering the inventory unlocks exactly
 * the recipes it lists, items held at join unlock too, a recipe the player knows isn't sent again, the lore-locked
 * recipes appear nowhere in it, and a data reload rebuilds the same index. The datagen equivalence with the old advancements is checked by a script.
 */
public class RecipeUnlockTests {
    private static final RegistryKey<Recipe<?>> BENCH = recipe("acacia_bench");
    private static final RegistryKey<Recipe<?>> FENCE = recipe("acacia_fence");
    private static final RegistryKey<Recipe<?>> LOCKED = recipe("lapidary/masterwork/amethyst_glass");

    private static RegistryKey<Recipe<?>> recipe(String path) {
        return RegistryKey.of(RegistryKeys.RECIPE, Identifier.of(MiddleEarth.MOD_ID, path));
    }

    private static ServerPlayerEntity player(TestContext context, String name) {
        return FakePlayer.get(context.getWorld(), new GameProfile(UUID.randomUUID(), name));
    }

    @GameTest
    public void triggerItemUnlocksItsRecipes(TestContext context) {
        ServerPlayerEntity player = player(context, "unlock_planks");
        List<RegistryKey<Recipe<?>>> listed = RecipeUnlocks.unlockedBy(Items.ACACIA_PLANKS);
        context.assertTrue(listed.contains(BENCH) && listed.contains(FENCE), "acacia planks don't list the bench and fence: " + listed);
        context.assertFalse(player.getRecipeBook().isUnlocked(BENCH), "the bench is known before the planks arrive");
        // vanilla's own trigger call, so the hook is what's tested
        Criteria.INVENTORY_CHANGED.trigger(player, player.getInventory(), new ItemStack(Items.ACACIA_PLANKS));
        for (RegistryKey<Recipe<?>> key : listed)
            context.assertTrue(player.getRecipeBook().isUnlocked(key), "not unlocked by acacia planks: " + key.getValue());
        context.complete();
    }

    // vanilla fires inventory_changed for every filled slot when a player joins (onSpawn opens the player's screen
    // handler, whose first content update reports each slot), so items held from before the update still unlock
    @GameTest
    public void heldItemsUnlockOnJoin(TestContext context) {
        ServerPlayerEntity player = player(context, "unlock_on_join");
        player.getInventory().setStack(0, new ItemStack(Items.ACACIA_PLANKS));
        context.assertFalse(player.getRecipeBook().isUnlocked(BENCH), "the bench is known before the join");
        player.onSpawn();
        context.assertTrue(player.getRecipeBook().isUnlocked(BENCH), "a held trigger item didn't unlock its recipe on join");
        context.complete();
    }

    @GameTest
    public void knownRecipesAreNotSentAgain(TestContext context) {
        ServerPlayerEntity player = player(context, "unlock_twice");
        int first = RecipeUnlocks.onInventoryChanged(player, new ItemStack(Items.ACACIA_PLANKS));
        int again = RecipeUnlocks.onInventoryChanged(player, new ItemStack(Items.ACACIA_PLANKS));
        context.assertTrue(first == RecipeUnlocks.unlockedBy(Items.ACACIA_PLANKS).size(), "the first unlock sent " + first + " recipes");
        context.assertTrue(again == 0, "a second unlock sent " + again + " known recipes again");
        context.assertTrue(RecipeUnlocks.onInventoryChanged(player, ItemStack.EMPTY) == 0, "an empty stack unlocked recipes");
        context.complete();
    }

    @GameTest
    public void lockedRecipesAreNotInTheIndex(TestContext context) {
        MinecraftServer server = context.getWorld().getServer();
        context.assertTrue(server.getRecipeManager().get(LOCKED).isPresent(), "the lore-locked recipe isn't loaded");
        context.assertTrue(server.getAdvancementLoader().get(LOCKED.getValue().withPrefixedPath("recipes/misc/")) != null,
                "the lore-locked recipe lost its advancement");
        ServerPlayerEntity player = player(context, "unlock_locked");
        Criteria.INVENTORY_CHANGED.trigger(player, player.getInventory(), new ItemStack(Items.AMETHYST_SHARD));
        context.assertFalse(player.getRecipeBook().isUnlocked(LOCKED), "the lore-locked recipe unlocked from an item");
        context.complete();
    }

    @GameTest
    public void reloadRebuildsTheIndex(TestContext context) {
        List<RegistryKey<Recipe<?>>> before = RecipeUnlocks.unlockedBy(Items.ACACIA_PLANKS);
        RecipeUnlocks.reload(context.getWorld().getServer().getResourceManager());
        context.assertTrue(before.equals(RecipeUnlocks.unlockedBy(Items.ACACIA_PLANKS)), "the reloaded index differs");
        context.complete();
    }
}
