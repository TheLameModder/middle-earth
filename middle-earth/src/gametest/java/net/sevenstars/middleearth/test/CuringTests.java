package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Blocks;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.nbt.NbtElement;
import net.minecraft.nbt.NbtOps;
import net.minecraft.recipe.input.CraftingRecipeInput;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.test.TestContext;
import net.minecraft.util.math.BlockPos;
import net.minecraft.world.GameMode;
import net.sevenstars.middleearth.config.GameplayConfigME;
import net.sevenstars.middleearth.features.cooking.CookingItems;
import net.sevenstars.middleearth.features.cooking.herb.DryingRackBlock;
import net.sevenstars.middleearth.features.cooking.herb.DryingRackBlockEntity;
import net.sevenstars.middleearth.features.cooking.herb.HerbBlocks;
import net.sevenstars.middleearth.features.curing.Cure;
import net.sevenstars.middleearth.features.curing.Curing;
import net.sevenstars.middleearth.features.curing.CuringItems;
import net.sevenstars.middleearth.features.curing.DryingClimate;
import net.sevenstars.middleearth.features.curing.SaltingRecipe;
import net.sevenstars.middleearth.features.curing.Salting;
import net.sevenstars.middleearth.features.dishes.DishIngredients;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Curing: the cure table, salting in the grid, and the rack refusing unsalted meat and curing salted meat. */
public class CuringTests {
    private static final int CURE_TICKS_ALLOWED = 200;

    private static Item item(String id) {
        return Registries.ITEM.get(net.minecraft.util.Identifier.of(id));
    }

    @GameTest
    public void everyMeatAndFishCuresOnce(TestContext context) {
        Registry<Cure> cures = context.getWorld().getRegistryManager().getOrThrow(Curing.CURE);
        Set<Item> inputs = new HashSet<>();
        Map<Item, String> lookOfResult = new HashMap<>();
        for (Cure cure : cures) {
            String id = Registries.ITEM.getId(cure.input()).toString();
            context.assertTrue(inputs.add(cure.input()), id + " is cured by one entry only");
            context.assertFalse(cure.air().isEmpty(), id + " cures into something");
            for (ItemStack result : List.of(cure.air(), cure.smoked())) {
                String had = lookOfResult.putIfAbsent(result.getItem(), cure.look());
                context.assertTrue(had == null || had.equals(cure.look()), id + ": a cured item keeps one hung look");
            }
        }
        List<String> expected = List.of("minecraft:beef", "minecraft:mutton", "minecraft:rabbit", "minecraft:porkchop", "minecraft:cod",
            "minecraft:salmon", "middle-earth:raw_horse", "wild-things:raw_venison", "middle-earth:raw_bacon", "middle-earth:raw_poultry_leg",
            "middle-earth:raw_poultry_nibbles", "middle-earth:raw_crab_claw", "middle-earth:raw_crab", "middle-earth:blind_cave_fish",
            "middle-earth:pike", "middle-earth:perch", "middle-earth:carp", "middle-earth:sturgeon");
        for (String id : expected) context.assertTrue(inputs.contains(item(id)), id + " is curable");
        for (String whole : List.of("minecraft:chicken", "wild-things:raw_duck", "middle-earth:beef_haunch", "middle-earth:whole_pig")) {
            context.assertFalse(inputs.contains(item(whole)), whole + " is not curable whole");
        }
        Cure beef = Cure.of(context.getWorld(), Items.BEEF);
        context.assertTrue(beef != null && beef.air().isOf(DishIngredients.DRIED_MEAT), "beef cures into Jerky");
        Cure pork = Cure.of(context.getWorld(), Items.PORKCHOP);
        context.assertTrue(pork != null && pork.air().isOf(CuringItems.SALT_PORK) && pork.smoked().isOf(CuringItems.SMOKED_PORK),
            "pork cures into Salt Pork, or Smoked Pork over a fire");
        Cure cod = Cure.of(context.getWorld(), Items.COD);
        context.assertTrue(cod != null && cod.air().isOf(DishIngredients.DRIED_COD) && cod.smoked().isOf(DishIngredients.SMOKED_COD),
            "cod keeps its dried and smoked items");
        Cure crab = Cure.of(context.getWorld(), CookingItems.RAW_CRAB);
        context.assertTrue(crab != null && crab.air().getCount() == 2, "a whole crab cures into its two claws");
        context.complete();
    }


    @GameTest
    public void climateSpeedsOrSlowsDrying(TestContext context) {
        context.assertEquals(GameplayConfigME.DRY_CLIMATE_PERCENT, DryingClimate.percent(true, false), "deserts and ash lands dry faster");
        context.assertEquals(GameplayConfigME.DRY_CLIMATE_PERCENT, DryingClimate.percent(true, true), "dry wins over damp");
        context.assertEquals(GameplayConfigME.DAMP_CLIMATE_PERCENT, DryingClimate.percent(false, true), "marshes dry slower");
        context.assertEquals(DryingClimate.NORMAL, DryingClimate.percent(false, false), "elsewhere dries at the normal pace");
        context.complete();
    }

    @GameTest
    public void saltedPiecesStackApartAndKeepTheirSalt(TestContext context) {
        ItemStack plain = new ItemStack(Items.COD);
        ItemStack salted = Salting.salted(new ItemStack(Items.COD), 1);
        context.assertFalse(ItemStack.areItemsAndComponentsEqual(plain, salted), "salted and unsalted cod don't stack together");
        context.assertTrue(ItemStack.areItemsAndComponentsEqual(salted, Salting.salted(new ItemStack(Items.COD), 3)),
            "salted cod stacks with salted cod");
        var ops = context.getWorld().getRegistryManager().getOps(NbtOps.INSTANCE);
        NbtElement saved = ItemStack.CODEC.encodeStart(ops, salted).getOrThrow();
        ItemStack loaded = ItemStack.CODEC.parse(ops, saved).getOrThrow();
        context.assertTrue(loaded.isOf(Items.COD) && Salting.isSalted(loaded), "salted cod keeps its salt through save and load");
        context.assertTrue(ItemStack.areItemsAndComponentsEqual(salted, loaded), "the loaded stack still stacks with the saved one");
        context.complete();
    }
    private static CraftingRecipeInput grid(ItemStack... stacks) {
        List<ItemStack> slots = new ArrayList<>(List.of(stacks));
        while (slots.size() < 9) slots.add(ItemStack.EMPTY);
        return CraftingRecipeInput.create(3, 3, slots);
    }

    @GameTest
    public void oneSaltSaltsUpToFourMatchingPieces(TestContext context) {
        SaltingRecipe recipe = new SaltingRecipe(net.minecraft.recipe.book.CraftingRecipeCategory.MISC);
        var world = context.getWorld();
        ItemStack salt = new ItemStack(CookingItems.SALT);
        ItemStack beef = new ItemStack(Items.BEEF);
        CraftingRecipeInput two = grid(salt, beef, beef.copy());
        context.assertTrue(recipe.matches(two, world), "salt and two beef match");
        ItemStack out = recipe.craft(two, world.getRegistryManager());
        context.assertTrue(out.isOf(Items.BEEF) && out.getCount() == 2 && Salting.isSalted(out), "two salted beef come out");
        context.assertTrue(recipe.matches(grid(new ItemStack(item("middle-earth:pink_salt")), beef), world), "pink salt salts too");
        context.assertFalse(recipe.matches(grid(salt, salt.copy(), beef), world), "two salts don't match");
        context.assertFalse(recipe.matches(grid(salt, beef, new ItemStack(Items.PORKCHOP)), world), "mixed meats don't match");
        context.assertFalse(recipe.matches(grid(salt, beef, beef, beef, beef, beef), world), "five pieces is too many");
        context.assertFalse(recipe.matches(grid(salt, out.copyWithCount(1)), world), "salted meat isn't salted again");
        context.assertFalse(recipe.matches(grid(salt, new ItemStack(Items.STICK)), world), "only curable pieces are salted");
        context.assertFalse(recipe.matches(grid(salt, new ItemStack(Items.CHICKEN)), world), "a whole chicken isn't salted");
        context.complete();
    }

    @GameTest(maxTicks = CURE_TICKS_ALLOWED + 40)
    public void rackRefusesUnsaltedMeatAndCuresSaltedMeat(TestContext context) {
        BlockPos rackPos = new BlockPos(1, 2, 1);
        context.setBlockState(rackPos.up(), Blocks.STONE.getDefaultState());
        context.setBlockState(rackPos, HerbBlocks.DRYING_RACK.getDefaultState().with(DryingRackBlock.HANGING, true));
        DryingRackBlockEntity rack = (DryingRackBlockEntity) context.getWorld().getBlockEntity(context.getAbsolutePos(rackPos));
        PlayerEntity player = context.createMockPlayer(GameMode.SURVIVAL);
        ItemStack beef = new ItemStack(Items.BEEF);
        rack.hang(context.getWorld(), player, beef);
        context.assertTrue(rack.bunch(0).isEmpty() && beef.getCount() == 1, "unsalted beef is refused");
        ItemStack salted = Salting.salted(new ItemStack(Items.BEEF), 1);
        context.assertTrue(rack.hang(context.getWorld(), player, salted), "salted beef hangs");
        context.assertTrue(Salting.isSalted(rack.bunch(0)), "the hung beef is the salted piece");
        int seconds = GameplayConfigME.DRYING_SECONDS;
        GameplayConfigME.DRYING_SECONDS = 1;
        context.waitAndRun(CURE_TICKS_ALLOWED, () -> {
            GameplayConfigME.DRYING_SECONDS = seconds;
            context.assertTrue(rack.bunch(0).isOf(DishIngredients.DRIED_MEAT), "salted beef cures into Jerky");
            context.assertEquals(DryingRackBlockEntity.STAGES - 1, rack.stage(0), "cured meat shows fully dry");
            context.complete();
        });
    }
}
