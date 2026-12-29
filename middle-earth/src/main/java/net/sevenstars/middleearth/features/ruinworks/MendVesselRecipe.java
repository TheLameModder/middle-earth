package net.sevenstars.middleearth.features.ruinworks;

import net.minecraft.block.Block;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.BlockStateComponent;
import net.minecraft.item.BlockItem;
import net.minecraft.item.ItemStack;
import net.minecraft.recipe.RecipeSerializer;
import net.minecraft.recipe.SpecialCraftingRecipe;
import net.minecraft.recipe.book.CraftingRecipeCategory;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.world.World;
import net.sevenstars.middleearth.block.special.pots.MendedPotBlock;
import org.jetbrains.annotations.Nullable;

import java.util.Optional;

/**
 * Mending in the crafting grid, for every ruin vessel at once: a broken vessel with some shards plus more of its
 * culture's shards gives it back with the sum, or the mended vessel when that makes it whole; two or more loose shards
 * of one culture start a broken vessel. A grid that would pass the whole count doesn't match, so no shard is lost.
 */
public class MendVesselRecipe extends SpecialCraftingRecipe {
    public static final RecipeSerializer<MendVesselRecipe> SERIALIZER = new SpecialRecipeSerializer<>(MendVesselRecipe::new);

    public MendVesselRecipe(CraftingRecipeCategory category) {
        super(category);
    }

    /** A grid read as a mend: the vessel and the shard count it comes out with. */
    record Plan(RuinVessel vessel, int result) {
    }

    @Override
    public boolean matches(CraftingRecipeInput grid, World world) {
        return plan(grid, world.getRegistryManager()) != null;
    }

    @Override
    public ItemStack craft(CraftingRecipeInput grid, RegistryWrapper.WrapperLookup lookup) {
        Plan plan = plan(grid, lookup);
        return plan == null ? ItemStack.EMPTY : result(plan.vessel(), plan.result());
    }

    /** The vessel item a count gives: the broken vessel holding it, or the mended one once whole. */
    public static ItemStack result(RuinVessel vessel, int count) {
        if (count >= vessel.shards()) {
            ItemStack mended = new ItemStack(vessel.mended());
            if (vessel.mended().getDefaultState().contains(MendedPotBlock.MENDED)) {
                mended.set(DataComponentTypes.BLOCK_STATE, BlockStateComponent.DEFAULT.with(MendedPotBlock.MENDED, true));
            }
            return mended;
        }
        ItemStack broken = new ItemStack(vessel.broken());
        broken.set(DataComponentTypes.BLOCK_STATE, BlockStateComponent.DEFAULT.with(BrokenVesselBlock.SHARDS, count));
        return broken;
    }

    /**
     * How many shards a broken vessel item holds: its saved count, 1 for one with none saved, and never the whole
     * count or more, since a broken vessel is always short of whole.
     */
    public static int heldBy(ItemStack broken) {
        Integer held = broken.getOrDefault(DataComponentTypes.BLOCK_STATE, BlockStateComponent.DEFAULT).getValue(BrokenVesselBlock.SHARDS);
        int whole = brokenVessel(broken) instanceof BrokenVesselBlock block ? block.whole() : BrokenVesselBlock.MAX_SHARDS;
        return held == null ? 1 : Math.min(held, whole - 1);
    }

    @Nullable
    static Plan plan(CraftingRecipeInput grid, RegistryWrapper.WrapperLookup lookup) {
        ItemStack broken = ItemStack.EMPTY, shard = ItemStack.EMPTY;
        int shards = 0;
        for (int i = 0; i < grid.size(); i++) {
            ItemStack stack = grid.getStackInSlot(i);
            if (stack.isEmpty()) continue;
            if (brokenVessel(stack) != null) {
                if (!broken.isEmpty()) return null;
                broken = stack;
            } else if (shard.isEmpty() || stack.isOf(shard.getItem())) {
                shard = stack;
                shards++;
            } else {
                return null;
            }
        }
        if (shard.isEmpty()) return null;
        Optional<RuinVessel> vessel = broken.isEmpty() ? RuinVessel.ofShard(lookup, shard.getItem())
            : RuinVessel.ofBroken(lookup, brokenVessel(broken));
        if (vessel.isEmpty() || !shard.isOf(vessel.get().shard())) return null;
        int held = broken.isEmpty() ? 0 : heldBy(broken);
        int result = Mending.craft(held, shards, vessel.get().shards());
        return result == Mending.NONE ? null : new Plan(vessel.get(), result);
    }

    @Nullable
    private static Block brokenVessel(ItemStack stack) {
        return stack.getItem() instanceof BlockItem item && item.getBlock() instanceof BrokenVesselBlock block ? block : null;
    }

    @Override
    public RecipeSerializer<MendVesselRecipe> getSerializer() {
        return SERIALIZER;
    }
}
