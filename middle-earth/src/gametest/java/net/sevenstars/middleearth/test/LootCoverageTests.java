package net.sevenstars.middleearth.test;

import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.TallPlantBlock;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.entity.ItemEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.loot.LootTable;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.RegistryWrapper;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.test.TestContext;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Box;
import net.minecraft.world.GameMode;
import net.sevenstars.middleearth.MiddleEarth;
import net.sevenstars.middleearth.block.registration.NatureBlockRegistryME;
import net.sevenstars.middleearth.features.cooking.CookingBlocks;
import net.sevenstars.middleearth.features.cooking.block.CandleLayeredCakeBlock;
import net.sevenstars.middleearth.features.cooking.block.LayeredCakeBlock;
import net.sevenstars.middleearth.features.cooking.brew.BrewContents;
import net.sevenstars.middleearth.features.cooking.cheese.Cheese;
import net.sevenstars.middleearth.features.cooking.cheese.CheeseWheelBlock;
import net.sevenstars.middleearth.features.cooking.cheese.CheeseWheelBlockEntity;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Block drops: every Middle-earth block with an item has a loot table, drops through its own code or is named as
 * dropping nothing; a cheese wheel, whole or cut, comes back to a survival player; a tall flower gives one flower
 * from either half; and a layered cake gives itself only while uncut, with its candle as well.
 */
public class LootCoverageTests {
    private static final BlockPos AT = new BlockPos(1, 2, 1);

    // dropsNothing() in their settings; their own code hands back the block or what it holds
    private static final Set<String> DROPS_THROUGH_CODE = Set.of("cheese_wheel", "large_forge", "set_bowl", "set_drinks", "ring_lore_ground_tome");
    // use another block's table on purpose
    private static final Set<String> BORROWS_A_TABLE = Set.of("oil_cauldron");
    // meant to give nothing when broken: spawners, structure tools, parts of a bigger block, technical and display
    // blocks, brushable ground, budding crystal and the egg traps
    private static final Set<String> DROPS_NOTHING = Set.of(
        "barrow_sarcophagus_spawner", "barrow_vault", "brigand_trial_spawner", "brigand_vault", "spider_trial_spawner", "spider_vault",
        "structure_manager", "orc_structure_manager", "structure_marker",
        "big_keg_part", "weapon_rack_part", "foundry_piece", "board_game_piece", "roasting_spit_rod",
        "edain_refinery_part", "edhel_refinery_part", "khazad_refinery_part", "morgul_refinery_part",
        "beam_light", "water_current", "hearth_grille",
        "buried_dirt", "buried_gravel", "buried_mud", "buried_sand", "buried_silt",
        "budding_citrine", "budding_glowstone", "budding_quartz", "budding_red_agate", "luminous_izheraban",
        "shelobite_larva_egg", "hanging_shelobite_larva_egg");

    @GameTest
    public void everyBlockWithAnItemDrops(TestContext context) {
        RegistryWrapper.Impl<LootTable> tables = context.getWorld().getServer().getReloadableRegistries()
            .createRegistryLookup().getOrThrow(RegistryKeys.LOOT_TABLE);
        List<String> missing = new ArrayList<>(), borrowed = new ArrayList<>();
        for (Block block : Registries.BLOCK) {
            Identifier id = Registries.BLOCK.getId(block);
            if (!id.getNamespace().equals(MiddleEarth.MOD_ID) || block.asItem() == Items.AIR) continue;
            String name = id.getPath();
            Optional<RegistryKey<LootTable>> key = block.getLootTableKey();
            if (key.isEmpty()) {
                if (!DROPS_THROUGH_CODE.contains(name) && !DROPS_NOTHING.contains(name)) missing.add(name + " (drops nothing in its settings)");
            } else if (tables.getOptional(key.get()).isEmpty()) {
                if (!DROPS_NOTHING.contains(name)) missing.add(name);
            } else if (!key.get().getValue().equals(id.withPrefixedPath("blocks/")) && !BORROWS_A_TABLE.contains(name)) {
                borrowed.add(name + " uses " + key.get().getValue());
            }
        }
        List<String> unknown = Stream.of(DROPS_THROUGH_CODE, BORROWS_A_TABLE, DROPS_NOTHING).flatMap(Set::stream)
            .filter(name -> !Registries.BLOCK.containsId(MiddleEarth.id(name))).toList();
        context.assertTrue(missing.isEmpty(), "blocks with an item and no drops: " + missing);
        context.assertTrue(borrowed.isEmpty(), "blocks using another block's table: " + borrowed);
        context.assertTrue(unknown.isEmpty(), "listed names that are not blocks: " + unknown);
        context.complete();
    }

    @GameTest
    public void aWholeCheeseWheelComesBack(TestContext context) {
        List<ItemStack> drops = breakWheel(context, Cheese.WEDGES);
        context.assertTrue(drops.size() == 1 && drops.getFirst().isOf(Cheese.WHEEL) && drops.getFirst().getCount() == 1,
            "a whole wheel drops one wheel, got " + drops);
        context.assertEquals(MiddleEarth.id("farmhouse_cheese"), Cheese.of(drops.getFirst()).brew(), "the wheel keeps its cheese");
        context.complete();
    }

    @GameTest
    public void aCutCheeseWheelGivesItsWedges(TestContext context) {
        List<ItemStack> drops = breakWheel(context, 2);
        context.assertTrue(drops.size() == 1 && drops.getFirst().isOf(Cheese.WEDGE) && drops.getFirst().getCount() == 2,
            "a wheel with two wedges left drops two wedges, got " + drops);
        context.assertEquals(MiddleEarth.id("farmhouse_cheese"), Cheese.of(drops.getFirst()).brew(), "the wedges keep their cheese");
        context.complete();
    }

    @GameTest
    public void aTallFlowerGivesOneFromEitherHalf(TestContext context) {
        for (DoubleBlockHalf half : DoubleBlockHalf.values()) {
            context.setBlockState(AT.down(), Blocks.GRASS_BLOCK.getDefaultState());
            TallPlantBlock.placeAt(context.getWorld(), NatureBlockRegistryME.HOBBIT_SUNFLOWERS.getDefaultState(), context.getAbsolutePos(AT), Block.NOTIFY_LISTENERS);
            BlockPos broken = half == DoubleBlockHalf.LOWER ? AT : AT.up();
            List<ItemStack> drops = breakAsSurvivalPlayer(context, broken);
            int flowers = drops.stream().filter(stack -> stack.isOf(NatureBlockRegistryME.HOBBIT_SUNFLOWERS.asItem())).mapToInt(ItemStack::getCount).sum();
            context.assertEquals(1, flowers, "breaking the " + half + " half gives one flower");
            context.assertTrue(context.getBlockState(AT).isAir() && context.getBlockState(AT.up()).isAir(), "both halves go");
        }
        context.complete();
    }

    @GameTest
    public void aLayeredCakeGivesItselfOnlyWhileUncut(TestContext context) {
        ServerWorld world = context.getWorld();
        BlockPos at = context.getAbsolutePos(AT);
        Item cake = CookingBlocks.LAYERED_CAKE.asItem();
        context.assertTrue(only(Block.getDroppedStacks(CookingBlocks.LAYERED_CAKE.getDefaultState(), world, at, null), cake, 1), "an uncut cake drops itself");
        BlockState cut = CookingBlocks.LAYERED_CAKE.getDefaultState().with(LayeredCakeBlock.BITES, 1);
        context.assertTrue(Block.getDroppedStacks(cut, world, at, null).isEmpty(), "a cut cake drops nothing");
        for (Block block : Registries.BLOCK) {
            if (!(block instanceof CandleLayeredCakeBlock candled)) continue;
            List<ItemStack> drops = Block.getDroppedStacks(candled.getDefaultState(), world, at, null);
            context.assertTrue(drops.size() == 2 && drops.stream().anyMatch(stack -> stack.isOf(candled.candle().asItem()))
                && drops.stream().anyMatch(stack -> stack.isOf(cake)), Registries.BLOCK.getId(block) + " drops its candle and the cake, got " + drops);
        }
        context.complete();
    }

    private static List<ItemStack> breakWheel(TestContext context, int wedges) {
        ServerWorld world = context.getWorld();
        context.setBlockState(AT.down(), Blocks.STONE.getDefaultState());
        context.setBlockState(AT, Cheese.WHEEL_BLOCK.getDefaultState().with(CheeseWheelBlock.WEDGES, wedges));
        boolean hasEntity = world.getBlockEntity(context.getAbsolutePos(AT)) instanceof CheeseWheelBlockEntity;
        context.assertTrue(hasEntity, "the wheel has its block entity");
        CheeseWheelBlockEntity wheel = (CheeseWheelBlockEntity) world.getBlockEntity(context.getAbsolutePos(AT));
        wheel.readComponents(Cheese.wheel(world, BrewContents.base(MiddleEarth.id("farmhouse_cheese"))));
        return breakAsSurvivalPlayer(context, AT);
    }

    // breaks the block as a survival player and returns what landed around it
    private static List<ItemStack> breakAsSurvivalPlayer(TestContext context, BlockPos relative) {
        ServerWorld world = context.getWorld();
        BlockPos at = context.getAbsolutePos(relative);
        Box around = new Box(at).expand(2);
        world.getEntitiesByClass(ItemEntity.class, around, item -> true).forEach(ItemEntity::discard);
        ServerPlayerEntity player = context.createMockCreativeServerPlayerInWorld();
        player.changeGameMode(GameMode.SURVIVAL);
        boolean broken = player.interactionManager.tryBreakBlock(at);
        MockPlayers.logOut(context, player);
        context.assertTrue(broken, "the player breaks " + world.getBlockState(at));
        List<ItemStack> drops = world.getEntitiesByClass(ItemEntity.class, around, item -> true).stream().map(ItemEntity::getStack).toList();
        world.getEntitiesByClass(ItemEntity.class, around, item -> true).forEach(ItemEntity::discard);
        return drops;
    }

    private static boolean only(List<ItemStack> drops, Item item, int count) {
        return drops.size() == 1 && drops.getFirst().isOf(item) && drops.getFirst().getCount() == count;
    }
}
